package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueue
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueueController
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 试穿手动队列（Issue #134）：id、指令文本、导入匹配、频率和持久化。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnManualQueueControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val day = 24L * 60L * 60L * 1000L
    private val now = 1_800_000_000_000L

    private fun request(
        id: String,
        createdAt: Long = now,
        status: TryOnRequestStatus = TryOnRequestStatus.PENDING,
        outfitId: String = "demo-1",
    ) = TryOnRequest(
        id = id,
        createdAtMillis = createdAt,
        outfitId = outfitId,
        itemNames = listOf("羊绒大衣", "针织打底"),
        status = status,
    )

    @Test fun requestIdFormatAndResultFileName() {
        val id = TryOnManualQueue.newRequestId("0123abcd")
        assertEquals("tryon-0123abcd", id)
        assertTrue(TryOnManualQueue.isValidRequestId(id))
        assertFalse(TryOnManualQueue.isValidRequestId("tryon-0123ABCd"))
        assertFalse(TryOnManualQueue.isValidRequestId("tryon-0123abc"))
        assertEquals("tryon-0123abcd-result.webp", TryOnManualQueue.resultFileName(id))
        assertThrows(IllegalArgumentException::class.java) {
            TryOnManualQueue.newRequestId("xyz")
        }
        // 随机 id 格式稳定
        repeat(50) { assertTrue(TryOnManualQueue.isValidRequestId(TryOnManualQueue.newRequestId())) }
    }

    @Test fun parseRequestIdFromFileNames() {
        assertEquals(
            "tryon-0123abcd",
            TryOnManualQueue.parseRequestId("tryon-0123abcd-result.webp"),
        )
        assertEquals(
            "tryon-0123abcd",
            TryOnManualQueue.parseRequestId("IMG_tryon-0123abcd (1).png"),
        )
        // 大写归一成小写
        assertEquals(
            "tryon-0123abcd",
            TryOnManualQueue.parseRequestId("TRYON-0123ABCD-result.webp"),
        )
        // id 后面紧跟十六进制字符不认，避免截错号
        assertNull(TryOnManualQueue.parseRequestId("tryon-0123abcd9-result.webp"))
        assertNull(TryOnManualQueue.parseRequestId("result.webp"))
        assertNull(TryOnManualQueue.parseRequestId(""))
        assertNull(TryOnManualQueue.parseRequestId(null))
    }

    @Test fun instructionTextCarriesIdItemsNamingAndForwardNote() {
        val req = request("tryon-0123abcd")
        val demo = TryOnManualQueue.instructionText(req, isDemo = true, hasRealPhotos = false)
        assertTrue(demo.contains("tryon-0123abcd"))
        assertTrue(demo.contains("羊绒大衣"))
        assertTrue(demo.contains("针织打底"))
        assertTrue(demo.contains("tryon-0123abcd-result.webp"))
        assertTrue(demo.contains("转发进 Marley 旁聊"))
        assertTrue(demo.contains("演示数据"))
        assertTrue(demo.contains("人物照和衣服照"))
        assertTrue(demo.contains("知情同意"))

        val withPhotos = TryOnManualQueue.instructionText(req, isDemo = false, hasRealPhotos = true)
        assertFalse(withPhotos.contains("演示数据"))
        assertTrue(withPhotos.contains("随这条消息一起发"))
    }

    @Test fun importMatchPrefersFileNameId() {
        val older = request("tryon-aaaa0001", createdAt = now - day)
        val newer = request("tryon-bbbb0002", createdAt = now)
        val match = TryOnManualQueue.matchImport(
            listOf(older, newer),
            "tryon-aaaa0001-result.webp",
        )
        assertTrue(match is TryOnManualQueue.ImportMatch.Matched)
        match as TryOnManualQueue.ImportMatch.Matched
        assertEquals("tryon-aaaa0001", match.request.id)
        assertTrue(match.viaFileNameId)
    }

    @Test fun importMatchWithoutIdUsesLatestPending() {
        val older = request("tryon-aaaa0001", createdAt = now - day)
        val newer = request("tryon-bbbb0002", createdAt = now)
        val doneNewest = request(
            "tryon-cccc0003",
            createdAt = now + 1000,
            status = TryOnRequestStatus.DONE,
        )
        val match = TryOnManualQueue.matchImport(listOf(older, newer, doneNewest), "result.png")
        assertTrue(match is TryOnManualQueue.ImportMatch.Matched)
        match as TryOnManualQueue.ImportMatch.Matched
        assertEquals("tryon-bbbb0002", match.request.id)
        assertFalse(match.viaFileNameId)
    }

    @Test fun importMatchFailuresAreExplicit() {
        // 无 pending
        assertEquals(
            TryOnManualQueue.ImportMatch.NoPending,
            TryOnManualQueue.matchImport(emptyList(), "result.png"),
        )
        assertEquals(
            TryOnManualQueue.ImportMatch.NoPending,
            TryOnManualQueue.matchImport(
                listOf(request("tryon-aaaa0001", status = TryOnRequestStatus.DONE)),
                null,
            ),
        )
        // 文件名 id 不在队列里，不挂到别的 pending 上
        val unknown = TryOnManualQueue.matchImport(
            listOf(request("tryon-aaaa0001")),
            "tryon-ffff9999-result.webp",
        )
        assertEquals(TryOnManualQueue.ImportMatch.UnknownId("tryon-ffff9999"), unknown)
        // 已完成不重复导入
        val finished = TryOnManualQueue.matchImport(
            listOf(request("tryon-aaaa0001", status = TryOnRequestStatus.DONE)),
            "tryon-aaaa0001-result.webp",
        )
        assertTrue(finished is TryOnManualQueue.ImportMatch.AlreadyFinished)
    }

    @Test fun statusTransitionsOnlyFromPending() {
        val pending = request("tryon-aaaa0001")
        val done = TryOnManualQueue.markDone(pending, "tryon-results/tryon-aaaa0001-result.webp")
        assertEquals(TryOnRequestStatus.DONE, done.status)
        assertEquals("tryon-results/tryon-aaaa0001-result.webp", done.resultPath)
        assertThrows(IllegalStateException::class.java) {
            TryOnManualQueue.markDone(done, "x.webp")
        }
        val failed = TryOnManualQueue.markFailed(pending, "读不到图片")
        assertEquals(TryOnRequestStatus.FAILED, failed.status)
        assertEquals("读不到图片", failed.failureReason)
        assertThrows(IllegalStateException::class.java) {
            TryOnManualQueue.markFailed(failed, "再失败")
        }
    }

    @Test fun frequencyWindowsAndRelaySuggestion() {
        val requests = listOf(
            request("tryon-00000001", createdAt = now),
            request("tryon-00000002", createdAt = now - 7 * day + 1),
            // 正好卡在 7 天窗口起点，不计入 7 天，计入 14 天
            request("tryon-00000003", createdAt = now - 7 * day),
            request("tryon-00000004", createdAt = now - 14 * day + 1),
            // 正好卡在 14 天窗口起点，不计入
            request("tryon-00000005", createdAt = now - 14 * day),
            // 未来时间不计入
            request("tryon-00000006", createdAt = now + day),
            // 失败也算发过
            request("tryon-00000007", createdAt = now - day, status = TryOnRequestStatus.FAILED),
        )
        val frequency = TryOnManualQueue.frequency(requests, now)
        assertEquals(3, frequency.last7Days)
        assertEquals(5, frequency.last14Days)
        assertFalse(frequency.suggestRelay)

        // 一周正好 10 次不建议，11 次建议
        val ten = (1..10).map { request("tryon-%08x".format(it), createdAt = now - it * 1000L) }
        assertFalse(TryOnManualQueue.frequency(ten, now).suggestRelay)
        val eleven = ten + request("tryon-0000000b", createdAt = now)
        val elevenFrequency = TryOnManualQueue.frequency(eleven, now)
        assertTrue(elevenFrequency.suggestRelay)
        assertTrue(elevenFrequency.summaryText().contains("中转队列"))
    }

    @Test fun sharePayloadOnlyCarriesPhotosWhenFilesExist() {
        val req = request("tryon-aaaa0001")
        val textOnly = TryOnManualQueue.sharePayload(req, isDemo = true, photoPaths = emptyList())
        assertFalse(textOnly.hasPhotos)
        assertTrue(textOnly.text.contains("演示数据"))
        val withPhotos = TryOnManualQueue.sharePayload(
            req,
            isDemo = false,
            photoPaths = listOf("/data/person.webp", "/data/coat.webp"),
        )
        assertTrue(withPhotos.hasPhotos)
        assertEquals(2, withPhotos.photoPaths.size)
    }

    @Test fun storeRoundTripsAndSurvivesRestart() {
        val dir = tempFolder.newFolder("files")
        val store = TryOnQueueStore(dir)
        assertTrue(store.load().isEmpty())
        val req = request("tryon-aaaa0001").copy(
            itemNames = listOf("羊绒大衣 \"驼色\"", "针织打底\n奶白", "包\\斜挎"),
        )
        store.upsert(req)
        store.upsert(TryOnManualQueue.markDone(req, "tryon-results/tryon-aaaa0001-result.webp"))
        // 新实例模拟重启
        val reloaded = TryOnQueueStore(dir).load()
        assertEquals(1, reloaded.size)
        assertEquals(TryOnRequestStatus.DONE, reloaded[0].status)
        assertEquals(req.itemNames, reloaded[0].itemNames)
        assertEquals("tryon-results/tryon-aaaa0001-result.webp", reloaded[0].resultPath)
    }

    @Test fun storeSkipsCorruptLinesAndFallsBackToBackup() {
        val dir = tempFolder.newFolder("files")
        val store = TryOnQueueStore(dir)
        store.upsert(request("tryon-aaaa0001"))
        store.upsert(request("tryon-bbbb0002"))
        val queueFile = File(dir, "tryon-queue/requests.jsonl")
        // 一行损坏，其余记录照常读出
        queueFile.appendText("这不是 JSON\n{\"id\":123}\n")
        assertEquals(2, TryOnQueueStore(dir).load().size)
        // 主文件整份损坏，退回备份，记录不丢
        queueFile.writeText("整份损坏")
        val fromBackup = TryOnQueueStore(dir).load()
        assertEquals(1, fromBackup.size)
        assertEquals("tryon-aaaa0001", fromBackup[0].id)
    }

    @Test fun controllerImportCopiesResultAndMarksDone() {
        val dir = tempFolder.newFolder("files")
        val controller = TryOnManualQueueController(TryOnQueueStore(dir))
        val created = controller.createRequest("demo-1", listOf("羊绒大衣"), now)
        assertEquals(TryOnRequestStatus.PENDING, created.status)

        val pngHeader = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0, 0, 0, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        val outcome = controller.importResult("${created.id}-result.webp", "webp") {
            ByteArrayInputStream(pngHeader)
        }
        assertTrue(outcome is TryOnManualQueueController.ImportOutcome.Done)
        outcome as TryOnManualQueueController.ImportOutcome.Done
        assertTrue(outcome.viaFileNameId)
        assertEquals(TryOnRequestStatus.DONE, outcome.request.status)
        val resultFile = controller.resultFile(outcome.request)
        assertTrue(resultFile != null && resultFile.exists() && resultFile.length() == 16L)
        assertTrue(resultFile!!.absolutePath.contains("tryon-results"))
        // 重启后状态还在
        val reloaded = TryOnManualQueueController(TryOnQueueStore(dir))
        assertEquals(TryOnRequestStatus.DONE, reloaded.requests()[0].status)
        assertEquals(created.id, reloaded.latestDoneForOutfit("demo-1")?.id)
    }

    @Test fun controllerImportWithoutPendingRejectsAndCopyFailureMarksFailed() {
        val dir = tempFolder.newFolder("files")
        val controller = TryOnManualQueueController(TryOnQueueStore(dir))
        val rejected = controller.importResult("result.png", "png") {
            ByteArrayInputStream(byteArrayOf(1))
        }
        assertTrue(rejected is TryOnManualQueueController.ImportOutcome.Rejected)
        assertTrue(
            (rejected as TryOnManualQueueController.ImportOutcome.Rejected)
                .message.contains("没有排队中的请求"),
        )

        val created = controller.createRequest("demo-1", listOf("羊绒大衣"), now)
        // 伪装成图片的坏文件明确拒绝，请求保持排队中，可以重新选图
        val invalid = controller.importResult("result.png", "png") {
            ByteArrayInputStream("这不是图片".toByteArray())
        }
        assertTrue(invalid is TryOnManualQueueController.ImportOutcome.Rejected)
        assertEquals(TryOnRequestStatus.PENDING, controller.requests()[0].status)
        // 文件头对但内容截断：真解码校验拦下，请求保持排队中
        val decodingController = TryOnManualQueueController(
            TryOnQueueStore(dir),
            imageValidator = { file -> file.length() > 16 },
        )
        val truncated = decodingController.importResult("result.png", "png") {
            ByteArrayInputStream(
                byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                    0, 0, 0, 0x0D, 0x49, 0x48, 0x44, 0x52,
                ),
            )
        }
        assertTrue(truncated is TryOnManualQueueController.ImportOutcome.Rejected)
        assertEquals(TryOnRequestStatus.PENDING, controller.requests()[0].status)
        val failed = controller.importResult("result.png", "png") { null }
        assertTrue(failed is TryOnManualQueueController.ImportOutcome.Rejected)
        assertEquals(TryOnRequestStatus.FAILED, controller.requests()[0].status)
        assertEquals(created.id, controller.requests()[0].id)
    }
}
