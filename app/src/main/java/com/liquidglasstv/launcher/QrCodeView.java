package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import java.nio.charset.StandardCharsets;

public class QrCodeView extends View {

    private static final int SIZE = 33;
    private static final int QUIET = 3;
    private static final int DATA_CODEWORDS = 80;
    private static final int EC_CODEWORDS = 20;
    private static final int TOTAL_CODEWORDS = DATA_CODEWORDS + EC_CODEWORDS;

    private boolean[][] modules = new boolean[SIZE][SIZE];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public QrCodeView(Context context) {
        super(context);
    }

    public QrCodeView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setQrText(String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        if (data.length > 78) {
            throw new IllegalArgumentException("QR payload too long");
        }
        boolean[][] m = new boolean[SIZE][SIZE];
        boolean[][] fn = new boolean[SIZE][SIZE];

        drawFinder(m, fn, 0, 0);
        drawFinder(m, fn, SIZE - 7, 0);
        drawFinder(m, fn, 0, SIZE - 7);

        for (int i = 8; i < SIZE - 8; i++) {
            if (!fn[6][i]) {
                m[6][i] = (i % 2 == 0);
                fn[6][i] = true;
            }
            if (!fn[i][6]) {
                m[i][6] = (i % 2 == 0);
                fn[i][6] = true;
            }
        }
        drawAlignment(m, fn, 26, 26);

        for (int i = 0; i < 9; i++) {
            fn[i][8] = true;
            fn[8][i] = true;
        }
        for (int i = SIZE - 8; i < SIZE; i++) {
            fn[i][8] = true;
            fn[8][i] = true;
        }

        byte[] cw = new byte[TOTAL_CODEWORDS];
        int[] bitPos = new int[]{0};
        putBits(cw, bitPos, 0x4, 4);
        putBits(cw, bitPos, data.length, 8);
        for (byte b : data) putBits(cw, bitPos, b & 0xFF, 8);
        putBits(cw, bitPos, 0, 4);
        while (bitPos[0] % 8 != 0) putBits(cw, bitPos, 0, 1);
        int idx = bitPos[0] / 8;
        boolean flip = true;
        while (idx < DATA_CODEWORDS) {
            cw[idx++] = (byte) (flip ? 0xEC : 0x11);
            flip = !flip;
        }
        byte[] ec = reedSolomon(cw, DATA_CODEWORDS, EC_CODEWORDS);
        System.arraycopy(ec, 0, cw, DATA_CODEWORDS, EC_CODEWORDS);

        boolean[] bits = new boolean[TOTAL_CODEWORDS * 8];
        for (int i = 0; i < TOTAL_CODEWORDS; i++) {
            for (int b = 0; b < 8; b++) {
                bits[i * 8 + b] = ((cw[i] >>> (7 - b)) & 1) != 0;
            }
        }
        int k = 0;
        for (int right = SIZE - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < SIZE; vert++) {
                boolean upward = ((right + 1) & 2) == 0;
                int row = upward ? SIZE - 1 - vert : vert;
                for (int j = 0; j < 2; j++) {
                    int col = right - j;
                    if (!fn[row][col] && k < bits.length) {
                        m[row][col] = bits[k++] ^ (((row + col) % 2) == 0);
                    }
                }
            }
        }
        writeFormat(m, fn, 1, 0);
        modules = m;
        invalidate();
    }

    private static void putBits(byte[] out, int[] pos, int value, int len) {
        for (int i = len - 1; i >= 0; i--) {
            int p = pos[0]++;
            if (p / 8 < out.length) {
                out[p / 8] |= (byte) (((value >>> i) & 1) << (7 - (p % 8)));
            }
        }
    }

    private static void drawFinder(boolean[][] m, boolean[][] fn, int x0, int y0) {
        for (int dy = -1; dy <= 7; dy++) {
            for (int dx = -1; dx <= 7; dx++) {
                int x = x0 + dx;
                int y = y0 + dy;
                if (x < 0 || y < 0 || x >= SIZE || y >= SIZE) continue;
                boolean dark = dx >= 0 && dx <= 6 && dy >= 0 && dy <= 6
                        && (dx == 0 || dx == 6 || dy == 0 || dy == 6
                            || (dx >= 2 && dx <= 4 && dy >= 2 && dy <= 4));
                m[y][x] = dark;
                fn[y][x] = true;
            }
        }
    }

    private static void drawAlignment(boolean[][] m, boolean[][] fn, int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int x = cx + dx;
                int y = cy + dy;
                m[y][x] = Math.abs(dx) == 2 || Math.abs(dy) == 2 || (dx == 0 && dy == 0);
                fn[y][x] = true;
            }
        }
    }

    private static void writeFormat(boolean[][] m, boolean[][] fn, int ecBits, int mask) {
        int data = (ecBits << 3) | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) setFormat(m, fn, 8, i, bits, i);
        setFormat(m, fn, 8, 7, bits, 6);
        setFormat(m, fn, 8, 8, bits, 7);
        setFormat(m, fn, 7, 8, bits, 8);
        for (int i = 9; i < 15; i++) setFormat(m, fn, 14 - i, 8, bits, i);
        for (int i = 0; i < 8; i++) setFormat(m, fn, SIZE - 1 - i, 8, bits, i);
        for (int i = 8; i < 15; i++) setFormat(m, fn, 8, SIZE - 15 + i, bits, i);
        setFormat(m, fn, 8, SIZE - 8, bits, -1);
    }

    private static void setFormat(boolean[][] m, boolean[][] fn, int x, int y, int bits, int i) {
        m[y][x] = i < 0 || ((bits >>> i) & 1) != 0;
        fn[y][x] = true;
    }

    private static int gfMul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    private static byte[] reedSolomon(byte[] data, int dataLen, int ecLen) {
        int[] gen = {1};
        for (int i = 0; i < ecLen; i++) {
            int[] next = new int[gen.length + 1];
            for (int j = 0; j < gen.length; j++) {
                next[j] ^= gen[j];
                next[j + 1] ^= gfMul(gen[j], gfPow(2, i));
            }
            gen = next;
        }
        byte[] result = new byte[ecLen];
        for (int i = 0; i < dataLen; i++) {
            int factor = (data[i] & 0xFF) ^ (result[0] & 0xFF);
            System.arraycopy(result, 1, result, 0, ecLen - 1);
            result[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                result[j] ^= (byte) gfMul(gen[j + 1], factor);
            }
        }
        return result;
    }

    private static int gfPow(int x, int p) {
        int r = 1;
        while (p > 0) {
            if ((p & 1) != 0) r = gfMul(r, x);
            x = gfMul(x, x);
            p >>>= 1;
        }
        return r;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int total = SIZE + QUIET * 2;
        float cell = Math.min(getWidth(), getHeight()) / (float) total;
        float pad = (Math.min(getWidth(), getHeight()) - cell * total) / 2f;
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        paint.setColor(Color.BLACK);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (modules[y][x]) {
                    float l = pad + (x + QUIET) * cell;
                    float t = pad + (y + QUIET) * cell;
                    canvas.drawRect(l, t, l + cell + 0.5f, t + cell + 0.5f, paint);
                }
            }
        }
    }
}
