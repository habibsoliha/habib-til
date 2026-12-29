package uz.habibacademy.skaner;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.ar.core.Anchor;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Camera;
import com.google.ar.core.Config;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;
import com.google.ar.core.Plane;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingFailureReason;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Xona burchaklarini belgilash: ekran markazidagi nishon polga tushirilgan nurning kesishgan nuqtasini ko'rsatadi,
 * «+ Burchak» bosilganda nuqta qo'yiladi. Birinchi burchakka qaytilganda xona yopiladi.
 */
public class SkanerActivity extends Activity implements GLSurfaceView.Renderer {
    private static final float YOPISH = 0.25f;      // birinchi burchakka shuncha metr yaqinlashsa, xona yopiladi
    private static final float ENG_UZOQ = 12f;      // bundan uzoq nuqta ishonchsiz
    private static final float POL_PAST = 0.6f;     // pol kameradan kamida shuncha past (stol usti pol deb olinmasin)

    private GLSurfaceView gl;
    private ChizmaView chizma;
    private TextView maslahat;
    private Button qosh, orqaga, tugat;
    private volatile Session session;
    private boolean ornatishSoraldi, boshlandi, yopilmoqda;

    private int vw, vh, tekstura = -1, dastur, aPos, aUv;
    private boolean teksturaBerildi;
    private final FloatBuffer ndc = fb(new float[] { -1, -1, 1, -1, -1, 1, 1, 1 });
    private final FloatBuffer uv = fb(new float[8]);

    private volatile boolean qoshNavbat, orqagaNavbat, tugatNavbat;
    private final List<Anchor> nuqta = new ArrayList<>(); // faqat GL oqimida
    private Plane pol;

    private static FloatBuffer fb(float[] a) {
        FloatBuffer b = ByteBuffer.allocateDirect(a.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(a).position(0);
        return b;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private Button tugma(String t, int fon, int rang) {
        Button b = new Button(this);
        b.setText(t); b.setTextColor(rang); b.setAllCaps(false); b.setTextSize(16); b.setMinHeight(dp(52));
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable(); g.setColor(fon); g.setCornerRadius(dp(26)); b.setBackground(g);
        b.setPadding(dp(16), 0, dp(16), 0);
        return b;
    }

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout ildiz = new FrameLayout(this);
        gl = new GLSurfaceView(this);
        gl.setPreserveEGLContextOnPause(true);
        gl.setEGLContextClientVersion(2);
        gl.setRenderer(this);
        gl.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        ildiz.addView(gl);
        chizma = new ChizmaView(this);
        ildiz.addView(chizma);

        FrameLayout ust = new FrameLayout(this);
        ust.setPadding(dp(14), dp(14), dp(14), dp(14));
        maslahat = new TextView(this);
        maslahat.setTextColor(Color.WHITE); maslahat.setTextSize(16); maslahat.setGravity(Gravity.CENTER);
        maslahat.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable g = new GradientDrawable(); g.setColor(0xCC003A24); g.setCornerRadius(dp(16)); maslahat.setBackground(g);
        maslahat.setText("Telefonni sekin yurgizib, polni ko'rsating");
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        mp.rightMargin = dp(60);
        ust.addView(maslahat, mp);
        Button x = tugma("✕", 0xFFFFFFFF, 0xFF003A24);
        x.setPadding(0, 0, 0, 0); x.setContentDescription("Yopish");
        x.setOnClickListener(v -> { setResult(RESULT_CANCELED); finish(); });
        ust.addView(x, new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP | Gravity.END));

        LinearLayout past = new LinearLayout(this);
        past.setGravity(Gravity.CENTER);
        orqaga = tugma("↶", 0xFFFFFFFF, 0xFF003A24); orqaga.setContentDescription("Oxirgi burchakni o'chirish");
        qosh = tugma("+ Burchak", 0xFFC9A227, 0xFF1B1B1B);
        tugat = tugma("Tayyor", 0xFF0F6B48, Color.WHITE);
        orqaga.setOnClickListener(v -> orqagaNavbat = true);
        qosh.setOnClickListener(v -> qoshNavbat = true);
        tugat.setOnClickListener(v -> tugatNavbat = true);
        LinearLayout.LayoutParams kichik = new LinearLayout.LayoutParams(dp(60), dp(56));
        LinearLayout.LayoutParams katta = new LinearLayout.LayoutParams(0, dp(56), 1.4f); katta.setMargins(dp(10), 0, dp(10), 0);
        LinearLayout.LayoutParams orta = new LinearLayout.LayoutParams(0, dp(56), 1f);
        past.addView(orqaga, kichik); past.addView(qosh, katta); past.addView(tugat, orta);
        ust.addView(past, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        ildiz.addView(ust);
        // tizim panellari va kamera o'yig'i ustiga chiqib ketmasin
        ust.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(dp(14) + i.getSystemWindowInsetLeft(), dp(14) + i.getSystemWindowInsetTop(), dp(14) + i.getSystemWindowInsetRight(), dp(18) + i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(ildiz);
        tugmalar(false, 0, false);
    }

    private void xato(String m) {
        if (isFinishing()) return;
        setResult(RESULT_CANCELED, new Intent().putExtra("xato", m));
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (session == null) {
            try {
                if (ArCoreApk.getInstance().requestInstall(this, !ornatishSoraldi) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    ornatishSoraldi = true;
                    return; // o'rnatilgach onResume qayta chaqiriladi
                }
                Session yangi = new Session(this);
                Config c = new Config(yangi);
                c.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL);
                c.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE);
                c.setFocusMode(Config.FocusMode.AUTO);
                c.setLightEstimationMode(Config.LightEstimationMode.DISABLED);
                yangi.configure(c);
                session = yangi;
            } catch (UnavailableUserDeclinedInstallationException e) {
                xato("Google Play Services for AR o'rnatilmadi"); return;
            } catch (Exception e) {
                xato("Bu telefonda kamera bilan o'lchash ishlamadi"); return;
            }
        }
        try { session.resume(); } catch (CameraNotAvailableException e) { xato("Kamera band. Boshqa ilovani yopib, qayta urinib ko'ring"); return; }
        boshlandi = true;
        gl.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!boshlandi) return;
        boshlandi = false;
        gl.onPause();        // avval chizish to'xtaydi, keyin sessiya
        session.pause();
    }

    @Override
    protected void onDestroy() {
        Session s = session; session = null;
        if (s != null) s.close();
        super.onDestroy();
    }

    // ---------- GL oqimi ----------
    @Override
    public void onSurfaceCreated(GL10 g, EGLConfig c) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0); tekstura = t[0]; teksturaBerildi = false;
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tekstura);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        dastur = GLES20.glCreateProgram();
        GLES20.glAttachShader(dastur, shader(GLES20.GL_VERTEX_SHADER, "attribute vec4 p; attribute vec2 u; varying vec2 v; void main(){ gl_Position = p; v = u; }"));
        GLES20.glAttachShader(dastur, shader(GLES20.GL_FRAGMENT_SHADER, "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 v; uniform samplerExternalOES t; void main(){ gl_FragColor = texture2D(t, v); }"));
        GLES20.glLinkProgram(dastur);
        aPos = GLES20.glGetAttribLocation(dastur, "p"); aUv = GLES20.glGetAttribLocation(dastur, "u");
    }

    private static int shader(int tur, String kod) {
        int s = GLES20.glCreateShader(tur); GLES20.glShaderSource(s, kod); GLES20.glCompileShader(s); return s;
    }

    @Override
    public void onSurfaceChanged(GL10 g, int w, int h) { vw = w; vh = h; GLES20.glViewport(0, 0, w, h); }

    @SuppressWarnings("deprecation")
    private int burilish() { return getWindowManager().getDefaultDisplay().getRotation(); }

    @Override
    public void onDrawFrame(GL10 g) {
        GLES20.glClearColor(0, 0, 0, 1); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        Session s = session;
        if (s == null || vw == 0) return;
        try {
            if (!teksturaBerildi) { s.setCameraTextureName(tekstura); teksturaBerildi = true; }
            s.setDisplayGeometry(burilish(), vw, vh);
            Frame f = s.update();
            fon(f);
            kadr(s, f);
        } catch (Throwable e) {
            android.util.Log.w("UySkaner", "kadr", e); // bitta kadr xatosi ilovani yiqitmasin
        }
    }

    private void fon(Frame f) {
        if (f.getTimestamp() == 0) return;
        ndc.position(0); uv.position(0);
        f.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, ndc, Coordinates2d.TEXTURE_NORMALIZED, uv);
        ndc.position(0); uv.position(0);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glUseProgram(dastur);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tekstura);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, ndc);
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 0, uv);
        GLES20.glEnableVertexAttribArray(aPos); GLES20.glEnableVertexAttribArray(aUv);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPos); GLES20.glDisableVertexAttribArray(aUv);
    }

    private void kadr(Session s, Frame f) {
        Camera cam = f.getCamera();
        if (cam.getTrackingState() != TrackingState.TRACKING) {
            qoshNavbat = false;
            chizma.yangila(null, null, null, false);
            holat(sabab(cam.getTrackingFailureReason()), false, nuqta.size(), false);
            return;
        }
        // eng past gorizontal tekislik = pol
        float camY = cam.getPose().ty();
        if (pol != null && pol.getSubsumedBy() != null) pol = pol.getSubsumedBy();
        if (nuqta.isEmpty()) {
            pol = null;
            for (Plane p : s.getAllTrackables(Plane.class))
                if (p.getTrackingState() == TrackingState.TRACKING && p.getSubsumedBy() == null && p.getType() == Plane.Type.HORIZONTAL_UPWARD_FACING
                    && camY - p.getCenterPose().ty() > POL_PAST && (pol == null || p.getCenterPose().ty() < pol.getCenterPose().ty())) pol = p;
        }
        float[] pr = new float[16], vi = new float[16], vp = new float[16];
        cam.getProjectionMatrix(pr, 0, 0.05f, 50f); cam.getViewMatrix(vi, 0); Matrix.multiplyMM(vp, 0, pr, 0, vi, 0);

        if (orqagaNavbat) { orqagaNavbat = false; if (!nuqta.isEmpty()) nuqta.remove(nuqta.size() - 1).detach(); }

        float[] nishon = null;
        if (pol != null) {
            float polY = nuqta.isEmpty() ? pol.getCenterPose().ty() : nuqta.get(0).getPose().ty();
            nishon = polgaNur(vp, polY);
        }
        boolean yopiladi = false;
        if (nishon != null && nuqta.size() >= 3) {
            float[] b = nuqta.get(0).getPose().getTranslation();
            if (masofa(b, nishon) < YOPISH) { nishon = b; yopiladi = true; }
        }
        boolean yakun = tugatNavbat; tugatNavbat = false;
        if (qoshNavbat) {
            qoshNavbat = false;
            if (yopiladi) yakun = true;
            else if (nishon != null && (nuqta.isEmpty() || masofa(nuqta.get(nuqta.size() - 1).getPose().getTranslation(), nishon) > 0.05f))
                nuqta.add(s.createAnchor(Pose.makeTranslation(nishon)));
        }
        if (yakun && nuqta.size() >= 3) { natija(); return; }

        List<float[]> d = new ArrayList<>();
        for (Anchor a : nuqta) d.add(a.getPose().getTranslation());
        chizma.yangila(d, nishon, vp, yopiladi);

        String m = pol == null ? "Telefonni sekin yurgizib, polni ko'rsating"
            : nishon == null ? "Nishonni pol va devor tutashgan joyga qarating"
            : yopiladi ? "Xona yopildi. «Yopish»ni bosing"
            : nuqta.isEmpty() ? "Nishonni xona burchagiga qarating va «+ Burchak»ni bosing"
            : nuqta.size() < 3 ? "Keyingi burchakka o'ting: devor bo'ylab ketma-ket"
            : "Davom eting yoki birinchi burchakka qaytib yoping";
        holat(m, nishon != null, nuqta.size(), yopiladi);
    }

    private static String sabab(TrackingFailureReason r) {
        switch (r) {
            case INSUFFICIENT_LIGHT: return "Xona qorong'i. Chiroqni yoqing";
            case EXCESSIVE_MOTION: return "Telefonni sekinroq yurgizing";
            case INSUFFICIENT_FEATURES: return "Naqshli yoki buyumli joyga qarating";
            case CAMERA_UNAVAILABLE: return "Kamera band. Boshqa ilovani yoping";
            default: return "Telefonni sekin yurgizib, polni ko'rsating";
        }
    }

    static float masofa(float[] a, float[] b) { return (float) Math.hypot(a[0] - b[0], a[2] - b[2]); }

    /** ekran markazidan chiqqan nur bilan y = polY tekisligi kesishuvi (yo'q yoki uzoq bo'lsa null) */
    private static float[] polgaNur(float[] vp, float polY) {
        float[] t = new float[16], a = new float[4], b = new float[4];
        if (!Matrix.invertM(t, 0, vp, 0)) return null;
        Matrix.multiplyMV(a, 0, t, 0, new float[] { 0, 0, -1, 1 }, 0);
        Matrix.multiplyMV(b, 0, t, 0, new float[] { 0, 0, 1, 1 }, 0);
        float ax = a[0] / a[3], ay = a[1] / a[3], az = a[2] / a[3], dx = b[0] / b[3] - ax, dy = b[1] / b[3] - ay, dz = b[2] / b[3] - az;
        if (dy > -1e-4f) return null;
        float k = (polY - ay) / dy;
        if (k <= 0) return null;
        float[] n = { ax + k * dx, polY, az + k * dz };
        return Math.hypot(n[0] - ax, n[2] - az) > ENG_UZOQ ? null : n;
    }

    private void natija() {
        if (yopilmoqda) return;
        yopilmoqda = true;
        StringBuilder j = new StringBuilder("{\"birlik\":\"m\",\"burchak\":[");
        for (int i = 0; i < nuqta.size(); i++) {
            float[] p = nuqta.get(i).getPose().getTranslation();
            j.append(i == 0 ? "" : ",").append(String.format(Locale.US, "[%.3f,%.3f]", p[0], p[2]));
        }
        String r = j.append("]}").toString();
        runOnUiThread(() -> { setResult(RESULT_OK, new Intent().putExtra("natija", r)); finish(); });
    }

    // ---------- UI ----------
    private String oxirgi = "";
    private void holat(String m, boolean nishonBor, int n, boolean yop) {
        String k = m + nishonBor + n + yop;
        if (k.equals(oxirgi)) return;
        oxirgi = k;
        runOnUiThread(() -> { maslahat.setText(m); tugmalar(nishonBor, n, yop); });
    }

    private void tugmalar(boolean nishonBor, int n, boolean yop) {
        qosh.setText(yop ? "Yopish" : "+ Burchak");
        yoq(qosh, nishonBor); yoq(orqaga, n > 0); yoq(tugat, n >= 3);
    }

    private static void yoq(View v, boolean y) { v.setEnabled(y); v.setAlpha(y ? 1f : .45f); }
}
