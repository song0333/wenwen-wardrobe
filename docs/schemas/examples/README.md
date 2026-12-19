# Muse 结果包样例

一件衣服的最小包说明，契约全文见 docs/MUSE-IMPORT-SPEC.md。
照片文件不入仓，样例不含朋友照片；哈希是全零占位值，
不能直接打包导入，产包时按实际字节重算 checksums.json
与 signature.json。四个 JSON 各自通过
docs/schemas/muse-import-v1.schema.json 对应定义校验。
