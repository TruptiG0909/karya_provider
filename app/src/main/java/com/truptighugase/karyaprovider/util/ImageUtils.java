package com.truptighugase.karyaprovider.util;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Prepares a picked photo for the "service-photos" bucket, which only accepts JPEG files up to 5 MB. */
public final class ImageUtils {

    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_SIDE = 1600;

    private ImageUtils() {
    }

    /** Decodes, rotates upright, scales down and compresses the image. Call on a background thread. */
    public static byte[] toUploadJpeg(Context context, Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) throw new IOException("Can't open the photo");
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("This file isn't a photo");

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= MAX_SIDE) {
            options.inSampleSize *= 2;
        }
        Bitmap bitmap;
        try (InputStream in = resolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(in, null, options);
        }
        if (bitmap == null) throw new IOException("Can't read this photo");

        bitmap = scaleAndRotate(bitmap, rotation(resolver, uri));

        int quality = 85;
        byte[] bytes;
        do {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
            bytes = out.toByteArray();
            quality -= 10;
        } while (bytes.length > MAX_BYTES && quality >= 35);
        bitmap.recycle();
        if (bytes.length > MAX_BYTES) throw new IOException("The photo is too large. Please choose a smaller one.");
        return bytes;
    }

    private static int rotation(ContentResolver resolver, Uri uri) {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) return 0;
            int orientation = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (IOException e) {
            return 0;
        }
    }

    private static Bitmap scaleAndRotate(Bitmap source, int degrees) {
        int longest = Math.max(source.getWidth(), source.getHeight());
        float scale = longest > MAX_SIDE ? (float) MAX_SIDE / longest : 1f;
        if (scale == 1f && degrees == 0) return source;
        Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);
        matrix.postRotate(degrees);
        Bitmap result = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
        if (result != source) source.recycle();
        return result;
    }
}
