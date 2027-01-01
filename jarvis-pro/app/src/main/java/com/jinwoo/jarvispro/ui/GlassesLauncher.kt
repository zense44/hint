package com.jinwoo.jarvispro.ui

import android.content.Context
import android.content.Intent
import androidx.xr.projected.ProjectedContext
import androidx.xr.projected.experimental.ExperimentalProjectedApi
import com.jinwoo.jarvispro.ProjectedMainActivity

/** 휴대폰의 "안경용 자비스 열기" 버튼: 안경 화면(XR Projected)에서 자비스 HUD를 띄운다. */
object GlassesLauncher {

    @OptIn(ExperimentalProjectedApi::class)
    fun open(context: Context): String {
        val intent = Intent(context, ProjectedMainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return try {
            val options = ProjectedContext.createProjectedActivityOptions(context)
            context.startActivity(intent, options.toBundle())
            "안경 화면에서 자비스를 열었습니다."
        } catch (e: Exception) {
            // 안경이 연결돼 있지 않거나 이 기기가 Projected 디스플레이를 지원하지 않으면
            // 휴대폰 화면에서 같은 HUD를 미리 열어 본다.
            try {
                context.startActivity(intent)
                "안경이 연결돼 있지 않아 휴대폰에서 자비스 HUD를 미리 열었습니다."
            } catch (e2: Exception) {
                "안경용 자비스 화면을 열지 못했습니다: ${e2.message ?: "알 수 없는 오류"}"
            }
        }
    }
}
