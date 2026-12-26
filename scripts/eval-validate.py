#!/usr/bin/env python3
"""Validate Eval task cards (docs/evals/tasks/*.yaml) with the standard library only.

Restricted YAML subset (see docs/evals/README.md): 2-space indentation,
block mappings/lists, plain or double-quoted scalars, integers, booleans,
empty list []. Anchors, aliases, flow collections, block scalars (| >),
tags and document markers are rejected, never guessed.

Checks: JSON Schema (task-card.schema.json, draft 2020-12 subset),
fixture id registered in docs/evals/fixtures/README.md, existing_tests
references resolvable in the repo, filename == card id, contiguous ids
in directory mode, shadow cards make zero external calls, and a scan
for credential-shaped strings.
"""
import argparse
import json
import re
import sys
from pathlib import Path

TOKEN_PATTERNS = [
    re.compile(r"ghp_[A-Za-z0-9]{20,}"),
    re.compile(r"github_pat_[A-Za-z0-9_]{20,}"),
    re.compile(r"sk-[A-Za-z0-9]{20,}"),
    re.compile(r"AKIA[A-Z0-9]{16}"),
    re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----"),
    re.compile(r"(?i)bearer\s+[A-Za-z0-9._\-]{20,}"),
    re.compile(r"[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"),
]
MAP_ENTRY = re.compile(r"^[A-Za-z_][A-Za-z0-9_]*:($| )")


class YamlError(ValueError):
    pass


def _scalar(text, lineno):
    text = text.strip()
    if text == "[]":
        return []
    if text.startswith('"'):
        try:
            value = json.loads(text)
        except json.JSONDecodeError as exc:
            raise YamlError(f"line {lineno}: bad quoted scalar: {exc}") from exc
        if not isinstance(value, str):
            raise YamlError(f"line {lineno}: quoted scalar must be a string")
        return value
    if text[:1] in "&*!|>{}[":
        raise YamlError(f"line {lineno}: unsupported YAML construct starting with {text[:1]!r}")
    if " #" in text:
        raise YamlError(f"line {lineno}: inline comments are outside the restricted subset")
    if re.fullmatch(r"-?\d+", text):
        return int(text)
    if text in ("true", "false"):
        return text == "true"
    if text in ("null", "~", ""):
        raise YamlError(f"line {lineno}: null/empty scalar outside the restricted subset; use [] or \"\"")
    return text


def _lines(raw):
    out = []
    for lineno, line in enumerate(raw.splitlines(), 1):
        if "\t" in line:
            raise YamlError(f"line {lineno}: tabs are outside the restricted subset")
        stripped = line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        if stripped in ("---", "..."):
            raise YamlError(f"line {lineno}: document markers are outside the restricted subset")
        indent = len(line) - len(line.lstrip(" "))
        if indent % 2:
            raise YamlError(f"line {lineno}: indentation must be a multiple of 2 spaces")
        out.append((indent, stripped, lineno))
    if not out:
        raise YamlError("empty document")
    if out[0][0] != 0:
        raise YamlError(f"line {out[0][2]}: document must start at indentation 0")
    return out


def _parse_block(lines, i, indent):
    if lines[i][1].startswith("- "):
        return _parse_list(lines, i, indent)
    return _parse_map(lines, i, indent)


def _parse_map(lines, i, indent):
    result = {}
    while i < len(lines) and lines[i][0] == indent and not lines[i][1].startswith("- "):
        _, text, lineno = lines[i]
        if not MAP_ENTRY.match(text):
            raise YamlError(f"line {lineno}: expected 'key: value' in mapping")
        key, _, rest = text.partition(":")
        if key in result:
            raise YamlError(f"line {lineno}: duplicate key {key!r}")
        rest = rest.strip()
        i += 1
        if rest:
            result[key] = _scalar(rest, lineno)
        else:
            j = i
            while j < len(lines) and lines[j][0] > indent:
                j += 1
            sub = lines[i:j]
            if not sub:
                raise YamlError(f"line {lineno}: key {key!r} has no value; use [] or \"\"")
            if sub[0][0] != indent + 2:
                raise YamlError(f"line {sub[0][2]}: nested block must indent exactly 2 spaces")
            value, used = _parse_block(sub, 0, indent + 2)
            if used != len(sub):
                raise YamlError(f"line {sub[used][2]}: inconsistent indentation")
            result[key] = value
            i = j
    return result, i


def _parse_list(lines, i, indent):
    result = []
    while i < len(lines) and lines[i][0] == indent and lines[i][1].startswith("- "):
        _, text, lineno = lines[i]
        content = text[2:].strip()
        if not content:
            raise YamlError(f"line {lineno}: empty list item outside the restricted subset")
        j = i + 1
        item_lines = [(indent + 2, content, lineno)]
        while j < len(lines) and lines[j][0] > indent:
            item_lines.append(lines[j])
            j += 1
        if len(item_lines) == 1 and not MAP_ENTRY.match(content):
            result.append(_scalar(content, lineno))
        else:
            if item_lines[1][0] != indent + 2 if len(item_lines) > 1 else False:
                raise YamlError(f"line {item_lines[1][2]}: list item continuation must indent exactly 2 spaces")
            value, used = _parse_block(item_lines, 0, indent + 2)
            if used != len(item_lines):
                raise YamlError(f"line {item_lines[used][2]}: inconsistent indentation")
            result.append(value)
        i = j
    return result, i


def parse_yaml_subset(raw):
    lines = _lines(raw)
    value, used = _parse_block(lines, 0, 0)
    if used != len(lines):
        raise YamlError(f"line {lines[used][2]}: inconsistent indentation")
    if not isinstance(value, dict):
        raise YamlError("task card document must be a mapping")
    return value


# --- minimal JSON Schema (draft 2020-12 subset used by docs/evals/schema) ---

def _type_ok(value, kind):
    return {
        "object": isinstance(value, dict),
        "array": isinstance(value, list),
        "string": isinstance(value, str),
        "integer": isinstance(value, int) and not isinstance(value, bool),
        "number": isinstance(value, (int, float)) and not isinstance(value, bool),
        "boolean": isinstance(value, bool),
        "null": value is None,
    }[kind]


def validate_schema(value, schema, root, path, errors):
    if "$ref" in schema:
        ref = schema["$ref"]
        if not ref.startswith("#/$defs/"):
            errors.append(f"{path}: unsupported $ref {ref}")
            return
        schema = root["$defs"][ref.split("/")[-1]]
    if "const" in schema and value != schema["const"]:
        errors.append(f"{path}: must equal {schema['const']!r}")
    if "enum" in schema and value not in schema["enum"]:
        errors.append(f"{path}: {value!r} not in {schema['enum']}")
    kinds = schema.get("type")
    if kinds:
        kinds = [kinds] if isinstance(kinds, str) else kinds
        if not any(_type_ok(value, k) for k in kinds):
            errors.append(f"{path}: expected type {kinds}, got {type(value).__name__}")
            return
    if isinstance(value, dict):
        for key in schema.get("required", []):
            if key not in value:
                errors.append(f"{path}: missing required field {key!r}")
        props = schema.get("properties", {})
        for key, item in value.items():
            if key in props:
                validate_schema(item, props[key], root, f"{path}.{key}", errors)
            elif schema.get("additionalProperties") is False:
                errors.append(f"{path}: unknown field {key!r}")
            elif isinstance(schema.get("additionalProperties"), dict):
                validate_schema(item, schema["additionalProperties"], root, f"{path}.{key}", errors)
    if isinstance(value, list):
        if len(value) < schema.get("minItems", 0):
            errors.append(f"{path}: needs at least {schema['minItems']} items")
        if schema.get("uniqueItems") and len({json.dumps(v, sort_keys=True) for v in value}) != len(value):
            errors.append(f"{path}: items must be unique")
        if "items" in schema:
            for idx, item in enumerate(value):
                validate_schema(item, schema["items"], root, f"{path}[{idx}]", errors)
    if isinstance(value, str):
        if len(value) < schema.get("minLength", 0):
            errors.append(f"{path}: shorter than minLength {schema['minLength']}")
        if "pattern" in schema and not re.search(schema["pattern"], value):
            errors.append(f"{path}: {value!r} does not match {schema['pattern']}")
    if isinstance(value, (int, float)) and not isinstance(value, bool):
        if "minimum" in schema and value < schema["minimum"]:
            errors.append(f"{path}: below minimum {schema['minimum']}")
        if "maximum" in schema and value > schema["maximum"]:
            errors.append(f"{path}: above maximum {schema['maximum']}")


def load_schema(repo_root, name):
    path = Path(repo_root) / "docs" / "evals" / "schema" / name
    return json.loads(path.read_text(encoding="utf-8"))


def fixture_registry(repo_root):
    path = Path(repo_root) / "docs" / "evals" / "fixtures" / "README.md"
    if not path.exists():
        return set()
    return set(re.findall(r"`(fx-[a-z0-9][a-z0-9\-]*)`", path.read_text(encoding="utf-8")))


def test_class_index(repo_root):
    names = set()
    test_root = Path(repo_root) / "app" / "src" / "test"
    if test_root.exists():
        for path in test_root.rglob("*.kt"):
            names.add(path.stem)
            names.update(re.findall(r"\bclass\s+([A-Za-z_][A-Za-z0-9_]*)", path.read_text(encoding="utf-8", errors="ignore")))
    return names


def _credential_hits(value, hits):
    """Collect credential patterns in decoded strings (keys and values).

    Scanning only the raw text is bypassable: a double-quoted scalar may
    carry JSON unicode escapes (for example ghp_\\u0041...) that decode
    into a credential-shaped string after the raw scan has passed.
    """
    if isinstance(value, str):
        for pattern in TOKEN_PATTERNS:
            if pattern.search(value):
                hits.add(pattern.pattern)
    elif isinstance(value, dict):
        for key, item in value.items():
            _credential_hits(key, hits)
            _credential_hits(item, hits)
    elif isinstance(value, list):
        for item in value:
            _credential_hits(item, hits)


def validate_card(path, repo_root, schema, fixtures, classes):
    errors = []
    raw = Path(path).read_text(encoding="utf-8")
    hits = {pattern.pattern for pattern in TOKEN_PATTERNS if pattern.search(raw)}
    try:
        card = parse_yaml_subset(raw)
    except YamlError as exc:
        errors.extend(
            f"{path}: credential-shaped string matched {hit!r}" for hit in sorted(hits))
        errors.append(f"{path}: {exc}")
        return None, errors
    _credential_hits(card, hits)
    errors.extend(
        f"{path}: credential-shaped string matched {hit!r}" for hit in sorted(hits))
    validate_schema(card, schema, schema, Path(path).name, errors)
    if errors:
        return card, errors
    if Path(path).stem != card["id"]:
        errors.append(f"{path}: filename must match card id {card['id']}")
    if card["fixture"]["id"] not in fixtures:
        errors.append(f"{path}: fixture {card['fixture']['id']} not registered in docs/evals/fixtures/README.md")
    for ref in card["existing_tests"]:
        target = ref.split()[0]
        if "/" in target:
            if not (Path(repo_root) / target).exists():
                errors.append(f"{path}: existing_tests path {target} does not exist")
        elif target not in classes:
            errors.append(f"{path}: existing_tests class {target} not found under app/src/test")
    if card["environment"]["kind"] == "e2e-maestro":
        # Journey cards must stay coupled to exactly one Maestro flow,
        # numbered to match the card (T13<->01 ... T19<->07), plus at
        # least one resolvable unit test class as corroborating judge.
        flows = [r.split()[0] for r in card["existing_tests"]
                 if r.split()[0].startswith("e2e/flows/")]
        classes_ref = [r.split()[0] for r in card["existing_tests"]
                       if "/" not in r.split()[0]]
        expected_flow = f"{int(card['id'][1:]) - 12:02d}-"
        if len(flows) != 1 or not flows[0].endswith(".yaml") \
                or not Path(flows[0]).name.startswith(expected_flow):
            errors.append(
                f"{path}: e2e-maestro card must reference exactly one "
                f"e2e/flows/{expected_flow}*.yaml flow, got {flows}")
        if not classes_ref:
            errors.append(
                f"{path}: e2e-maestro card needs at least one unit test class")
    if card["mode"] == "shadow" and card["cost"]["external_calls"] != 0:
        errors.append(f"{path}: shadow cards must set cost.external_calls to 0")
    if len(card["changelog"]) < card["version"]:
        errors.append(f"{path}: changelog needs at least one entry per version")
    return card, errors


def validate_paths(paths, repo_root):
    schema = load_schema(repo_root, "task-card.schema.json")
    fixtures = fixture_registry(repo_root)
    classes = test_class_index(repo_root)
    errors, cards = [], {}
    for path in paths:
        card, card_errors = validate_card(path, repo_root, schema, fixtures, classes)
        errors.extend(card_errors)
        if card and isinstance(card.get("id"), str):
            if card["id"] in cards:
                errors.append(f"duplicate card id {card['id']}")
            cards[card["id"]] = card
    return cards, errors


def validate_directory(directory, repo_root):
    paths = sorted(Path(directory).glob("T*.yaml"))
    if not paths:
        return {}, [f"{directory}: no T*.yaml task cards found"]
    cards, errors = validate_paths(paths, repo_root)
    numbers = sorted(int(card_id[1:]) for card_id in cards)
    if numbers != list(range(1, len(numbers) + 1)):
        errors.append(f"task card ids must be contiguous from T01, got {sorted(cards)}")
    return cards, errors


def main(argv=None):
    parser = argparse.ArgumentParser(description="Validate Eval task cards")
    parser.add_argument("targets", nargs="+", help="task card directory or T*.yaml files")
    parser.add_argument("--repo-root", default=str(Path(__file__).resolve().parent.parent))
    args = parser.parse_args(argv)
    errors, total = [], 0
    for target in args.targets:
        path = Path(target)
        if path.is_dir():
            cards, errs = validate_directory(path, args.repo_root)
        else:
            cards, errs = validate_paths([path], args.repo_root)
        total += len(cards)
        errors.extend(errs)
    if errors:
        for error in errors:
            print(f"FAIL {error}")
        print(f"eval-validate: {len(errors)} error(s)")
        return 1
    print(f"eval-validate: OK {total} task card(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
