package com.wenwen.wardrobe.ui.flowimport

/**
 * 相机权限分类（Issue #312，信任批 P0-6）。
 *
 * 永久拒绝不能只看 rationale：首次申请前 rationale 也是 false。
 * 只有申请过、当前未授予、系统不再建议说明时，才判永久拒绝，
 * 出口给去系统设置开启，不再反复弹一个不会出现的权限框。
 */
enum class CameraAccess {
    GRANTED,
    DENIED_RETRYABLE,
    DENIED_PERMANENT,
}

fun classifyCameraAccess(
    granted: Boolean,
    askedBefore: Boolean,
    shouldShowRationale: Boolean,
): CameraAccess = when {
    granted -> CameraAccess.GRANTED
    askedBefore && !shouldShowRationale -> CameraAccess.DENIED_PERMANENT
    else -> CameraAccess.DENIED_RETRYABLE
}
