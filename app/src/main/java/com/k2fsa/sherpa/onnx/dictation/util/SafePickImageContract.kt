package com.k2fsa.sherpa.onnx.dictation.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContract

/**
 * 针对各品牌手机（尤其是 Xiaomi HyperOS / Android 16）的高兼容度相册选择 Contract
 * 核心原理：
 * 1. 优先调用系统原生相册 ACTION_PICK (content://media/external/images/media)
 *    成功绕过 Xiaomi HyperOS 2 / Android 16 中 com.android.photopicker.hyper.HyperMainActivity
 *    调用 com.miui.securitycenter.provider 产生的 fatal 崩溃
 * 2. 当设备未安装原生相册时，自动降级为 ACTION_GET_CONTENT
 */
class SafePickImageContract : ActivityResultContract<Unit, Uri?>() {

    override fun createIntent(context: Context, input: Unit): Intent {
        val pickIntent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            type = "image/*"
        }
        val resolveInfo = pickIntent.resolveActivity(context.packageManager)
        if (resolveInfo != null) {
            return pickIntent
        }
        return Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}
