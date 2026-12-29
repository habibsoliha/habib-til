package uz.habibacademy.skaner;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.opengl.Matrix;
import android.view.View;
import java.util.List;
import java.util.Locale;

/** Kamera tasviri ustidagi nishon, burchaklar, devor chiziqlari va uzunliklar */
class ChizmaView extends View {
    private static class Kadr { List<float[]> n; float[] nishon, vp; boolean yop; }
    private volatile Kadr kadr;
    private final Paint chiziq = new Paint(Paint.ANTI_ALIAS_FLAG), nuqta = new Paint(Paint.ANTI_ALIAS_FLAG), yozuv = new Paint(Paint.ANTI_ALIAS_FLAG), fon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    ChizmaView(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
        chiziq.setStrokeWidth(4 * d); chiziq.setStrokeCap(Paint.Cap.ROUND); chiziq.setStyle(Paint.Style.STROKE);
        yozuv.setColor(0xFFFFFFFF); yozuv.setTextSize(16 * d); yozuv.setTextAlign(Paint.Align.CENTER); yozuv.setFakeBoldText(true);
        fon.setColor(0xDD003A24);
    }

    /** GL oqimidan chaqiriladi */
    void yangila(List<float[]> n, float[] nishon, float[] vp, boolean yop) {
        Kadr k = null;
        if (vp != null) { k = new Kadr(); k.n = n; k.nishon = nishon; k.vp = vp; k.yop = yop; }
        kadr = k; postInvalidateOnAnimation();
    }

    private static float[] clip(float[] vp, float[] p) {
        float[] o = new float[4]; Matrix.multiplyMV(o, 0, vp, 0, new float[] { p[0], p[1], p[2], 1 }, 0); return o;
    }

    /** kamera orqasidagi qism kesiladi; ko'rinmasa null */
    private float[] kesma(float[] vp, float[] a, float[] b) {
        float[] p = clip(vp, a), q = clip(vp, b); final float e = 0.05f;
        if (p[3] < e && q[3] < e) return null;
        if (p[3] < e || q[3] < e) {
            float t = (e - p[3]) / (q[3] - p[3]); float[] m = new float[4];
            for (int i = 0; i < 4; i++) m[i] = p[i] + t * (q[i] - p[i]);
            if (p[3] < e) p = m; else q = m;
        }
        float w = getWidth(), h = getHeight();
        return new float[] { (p[0] / p[3] + 1) * w / 2, (1 - p[1] / p[3]) * h / 2, (q[0] / q[3] + 1) * w / 2, (1 - q[1] / q[3]) * h / 2 };
    }

    private void devor(Canvas c, float[] vp, float[] a, float[] b, int rang) {
        float[] k = kesma(vp, a, b); if (k == null) return;
        chiziq.setColor(rang); c.drawLine(k[0], k[1], k[2], k[3], chiziq);
        float m = SkanerActivity.masofa(a, b); if (m < 0.05f) return;
        String t = String.format(Locale.US, "%.2f m", m);
        float x = (k[0] + k[2]) / 2, y = (k[1] + k[3]) / 2, w = yozuv.measureText(t) / 2 + 9 * d;
        c.drawRoundRect(x - w, y - 15 * d, x + w, y + 13 * d, 12 * d, 12 * d, fon);
        c.drawText(t, x, y + 5 * d, yozuv);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        Kadr k = kadr;
        if (k != null) {
            for (int i = 1; i < k.n.size(); i++) devor(c, k.vp, k.n.get(i - 1), k.n.get(i), 0xFFC9A227);
            if (k.nishon != null && !k.n.isEmpty()) devor(c, k.vp, k.n.get(k.n.size() - 1), k.nishon, k.yop ? 0xFFC9A227 : 0xCCFFFFFF);
            for (int i = 0; i < k.n.size(); i++) {
                float[] p = clip(k.vp, k.n.get(i)); if (p[3] < 0.05f) continue;
                float x = (p[0] / p[3] + 1) * cx, y = (1 - p[1] / p[3]) * cy;
                nuqta.setColor(0xFFFFFFFF); c.drawCircle(x, y, 9 * d, nuqta);
                nuqta.setColor(i == 0 ? 0xFFC62828 : 0xFF0F6B48); c.drawCircle(x, y, 6 * d, nuqta);
            }
        }
        boolean bor = k != null && k.nishon != null;
        chiziq.setColor(bor ? 0xFFC9A227 : 0x99FFFFFF);
        c.drawCircle(cx, cy, 16 * d, chiziq);
        nuqta.setColor(bor ? 0xFFC9A227 : 0x99FFFFFF); c.drawCircle(cx, cy, 3 * d, nuqta);
    }
}
