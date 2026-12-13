package com.jldaii.akstory.core.books;

import android.os.ParcelFileDescriptor;
import android.graphics.Bitmap;

/** 只暴露页数与有限分辨率的栅格内容。 */
interface IPdfBook {
    /** 校验文档并返回总页数。 */
    int count(in ParcelFileDescriptor source);
    /** 按零起始页码绘制，位图通过 Binder 的共享内存传递。 */
    Bitmap render(in ParcelFileDescriptor source, int index, int width, String query);
    /** 在支持文字层的系统上提取单页文本。 */
    String text(in ParcelFileDescriptor source, int index);
}
