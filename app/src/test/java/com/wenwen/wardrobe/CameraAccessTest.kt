package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.flowimport.CameraAccess
import com.wenwen.wardrobe.ui.flowimport.classifyCameraAccess
import org.junit.Assert.assertEquals
import org.junit.Test

/** Issue #312：永久拒绝判定，首次申请前 rationale=false 不能误判。 */
class CameraAccessTest {
    @Test fun grantedWins() {
        assertEquals(
            CameraAccess.GRANTED,
            classifyCameraAccess(granted = true, askedBefore = true, shouldShowRationale = false),
        )
    }

    @Test fun firstAskIsRetryable() {
        assertEquals(
            CameraAccess.DENIED_RETRYABLE,
            classifyCameraAccess(granted = false, askedBefore = false, shouldShowRationale = false),
        )
    }

    @Test fun deniedWithRationaleIsRetryable() {
        assertEquals(
            CameraAccess.DENIED_RETRYABLE,
            classifyCameraAccess(granted = false, askedBefore = true, shouldShowRationale = true),
        )
    }

    @Test fun deniedWithoutRationaleAfterAskIsPermanent() {
        assertEquals(
            CameraAccess.DENIED_PERMANENT,
            classifyCameraAccess(granted = false, askedBefore = true, shouldShowRationale = false),
        )
    }
}
