package net.kdt.pojavlaunch;

import static net.kdt.pojavlaunch.Tools.shareLog;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

@Keep
public class ExitActivity extends AppCompatActivity {
    @Override protected void attachBaseContext(android.content.Context base) {
        net.kdt.pojavlaunch.utils.LocaleUtils.configureActivity(this);
        super.attachBaseContext(base);
    }


    @SuppressLint("StringFormatInvalid") //invalid on some translations but valid on most, cant fix that atm
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int code = -1;
        boolean isSignal = false;
        Bundle extras = getIntent().getExtras();
        if(extras != null) {
            code = extras.getInt("code",-1);
            isSignal = extras.getBoolean("isSignal", false);
        }

        int message = isSignal ? R.string.mcn_signal_title : R.string.mcn_exit_title;

        AlertDialog.Builder report = new AlertDialog.Builder(this, R.style.BattlyDialog)
                .setPositiveButton(R.string.main_share_logs, (dialog, which) -> shareLog(this))
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(dialog -> ExitActivity.this.finish());
        CrashReportDialog.show(report, R.string.global_error, getString(message, code), null);
    }

    public static void showExitMessage(Context ctx, int code, boolean isSignal) {
        net.kdt.pojavlaunch.presencex.PresenceX.stopGame(ctx);
        Intent i = new Intent(ctx,ExitActivity.class);
        i.putExtra("code",code);
        i.putExtra("isSignal", isSignal);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

}
