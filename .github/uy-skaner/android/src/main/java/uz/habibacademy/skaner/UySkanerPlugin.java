package uz.habibacademy.skaner;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import com.google.ar.core.ArCoreApk;
import org.json.JSONException;

/** mavjud() -> { turi: "nuqta" | "yoq" };  olch() -> { burchak: [[x, z], ...] } metrda, yuqoridan ko'rinish */
@CapacitorPlugin(name = "UySkaner", permissions = { @Permission(alias = "camera", strings = { Manifest.permission.CAMERA }) })
public class UySkanerPlugin extends Plugin {

    @PluginMethod
    public void mavjud(PluginCall call) {
        getActivity().runOnUiThread(() ->
            ArCoreApk.getInstance().checkAvailabilityAsync(getContext().getApplicationContext(), a -> {
                JSObject r = new JSObject();
                r.put("turi", a.isSupported() ? "nuqta" : "yoq");
                r.put("holat", a.name());
                call.resolve(r);
            })
        );
    }

    @PluginMethod
    public void olch(PluginCall call) {
        if (getPermissionState("camera") != PermissionState.GRANTED) requestPermissionForAlias("camera", call, "ruxsat");
        else och(call);
    }

    @PermissionCallback
    private void ruxsat(PluginCall call) {
        if (getPermissionState("camera") == PermissionState.GRANTED) och(call);
        else call.reject("Kameraga ruxsat berilmadi", "RUXSAT");
    }

    private void och(PluginCall call) {
        startActivityForResult(call, new Intent(getContext(), SkanerActivity.class), "natija");
    }

    @ActivityCallback
    private void natija(PluginCall call, ActivityResult r) {
        if (call == null) return;
        Intent d = r.getData();
        String j = d == null ? null : d.getStringExtra("natija");
        if (r.getResultCode() == Activity.RESULT_OK && j != null) {
            try { call.resolve(new JSObject(j)); } catch (JSONException e) { call.reject("Natija o'qilmadi", "XATO"); }
        } else {
            String x = d == null ? null : d.getStringExtra("xato");
            call.reject(x == null ? "Bekor qilindi" : x, x == null ? "BEKOR" : "XATO");
        }
    }
}
