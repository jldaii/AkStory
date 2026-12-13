package com.custom

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.TypedValue
import com.custom.views.R

/** 按屏幕密度把浮点 dp 转为像素，保留小数精度。 */
val Float.dp
    get() = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        this,
        Resources.getSystem().displayMetrics
    )

/** 整数 dp 共用浮点密度换算。 */
val Int.dp
    get() = this.toFloat().dp

/** 先读取资源尺寸，再按指定像素宽度等比解码头像，供视图缓存。 */
fun getAvatar(res: Resources, width: Int): Bitmap {
    val options = BitmapFactory.Options()
    options.inJustDecodeBounds = true
    BitmapFactory.decodeResource(res, R.drawable.avatar_rengwuxian, options)
    options.inJustDecodeBounds = false
    options.inDensity = options.outWidth
    options.inTargetDensity = width
    return BitmapFactory.decodeResource(res, R.drawable.avatar_rengwuxian, options)
}
