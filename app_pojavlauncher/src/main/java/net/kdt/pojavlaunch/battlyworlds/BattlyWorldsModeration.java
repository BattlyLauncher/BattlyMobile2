package net.kdt.pojavlaunch.battlyworlds;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Gravity;
import android.text.InputType;
import android.widget.Toast;
import android.text.InputFilter;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import org.json.JSONObject;
import net.kdt.pojavlaunch.utils.LauncherUi;

final class BattlyWorldsModeration {
    private static final String BASE = "https://api.battlylauncher.com/api/v2/battlyworlds";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static String lastNotice = "";
    private static boolean monitoring;
    private static final java.util.concurrent.atomic.AtomicLong ACCESS_REVISION = new java.util.concurrent.atomic.AtomicLong();

    static void invalidatePendingAuthorizations() {
        ACCESS_REVISION.incrementAndGet();
    }

    static void authorize(Activity activity, String scope, Runnable allowed) {
        if (activity == null || activity.isFinishing()) return;
        final String token = BattlyWorldsInvites.getBattlyToken(activity);
        final long revision = ACCESS_REVISION.get();
        new Thread(() -> {
            try {
                JsonObject response = status(token);
                JsonObject restriction = BattlyWorldsRestriction.find(response, scope);
                MAIN.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed() || revision != ACCESS_REVISION.get()
                            || !token.equals(BattlyWorldsInvites.getBattlyToken(activity))) return;
                    if (restriction == null) allowed.run();
                    else notice(activity, reason(restriction));
                });
            } catch (Exception error) {
                MAIN.post(() -> Toast.makeText(activity, R.string.battlyworlds_moderation_unavailable, Toast.LENGTH_LONG).show());
            }
        }, "Worlds-access-check").start();
    }

    private static JsonObject status(String token) throws Exception {
        if (token.isEmpty()) throw new IllegalStateException("Battly account required");
        JsonObject response = BattlyWorldsInvites.getAuthorizedJson(BASE + "/moderation/me", token);
        if (response == null || !response.has("restrictions") || !response.get("restrictions").isJsonArray()) throw new IllegalStateException("Access check unavailable");
        return response;
    }

    private static String reason(JsonObject row) {
        String reason = row.has("reason") && row.get("reason").isJsonPrimitive() ? row.get("reason").getAsString() : "";
        if (reason.length() > 1000) reason = reason.substring(0,1000);
        String end = row.has("expiresAt") && row.get("expiresAt").isJsonPrimitive() ? row.get("expiresAt").getAsString() : "";
        return reason + (end.isEmpty() ? "" : " · " + end);
    }

    static void receive(Activity activity, JSONObject payload) {
        if (activity == null) return;
        try {
            JsonObject row = Tools.GLOBAL_GSON.fromJson(payload.toString(), JsonObject.class);
            JsonObject response = new JsonObject(); JsonArray rows = new JsonArray(); rows.add(row); response.add("restrictions",rows);
            apply(activity,response);
        } catch (Exception ignored) { }
    }

    private static void apply(Activity activity, JsonObject response) {
        if(activity.isFinishing() || activity.isDestroyed())return;
        JsonObject room = BattlyWorldsRestriction.find(response, BattlyWorldsManager.isHosting() ? "host" : "join");
        JsonObject voice = BattlyWorldsRestriction.find(response, "voice");
        if (voice != null) {
            invalidatePendingAuthorizations();
            BattlyWorldsVoiceManager.leave();
        }
        if (room != null) {
            BattlyWorldsManager.setWaiting(activity, true);
            BattlyWorldsInvites.stopPublicRoomHeartbeat();
            BattlyWorldsPreferences.clearActiveRoomCode(activity);
        }
        JsonObject restriction = room != null ? room : voice;
        String message = restriction == null ? "" : reason(restriction);
        if (restriction != null && message.isEmpty()) message = activity.getString(R.string.battlyworlds_restricted_title);
        if (!message.isEmpty() && !message.equals(lastNotice)) { lastNotice=message;notice(activity,message); }
        if(message.isEmpty()) lastNotice="";
    }

    static void startMonitoring() {
        if(monitoring)return;monitoring=true;
        MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                Activity activity=BattlyWorldsManager.getAttachedActivity();
                if(activity!=null && !activity.isFinishing() && BattlyWorldsManager.isRoomActive()) {
                    String token=BattlyWorldsInvites.getBattlyToken(activity);
                    new Thread(()->{
                        try { JsonObject response=status(token);MAIN.post(()->{if(!activity.isFinishing() && token.equals(BattlyWorldsInvites.getBattlyToken(activity)))apply(activity,response);}); }
                        catch(Exception ignored) { /* A network outage is not a moderation decision. */ }
                    },"Worlds-moderation-check").start();
                }
                MAIN.postDelayed(this,15000);
            }
        },15000);
    }

    private static void notice(Activity activity, String reason) {
        BattlyWorldsPanel notice = new BattlyWorldsPanel(activity, R.string.battlyworlds_restricted_title,
                R.drawable.battlyworlds_report_flag, 460);
        if (!reason.isEmpty()) notice.message(reason);
        notice.done();
        notice.show();
    }

    static void chooseReport(Activity activity) {
        BattlyWorldsPanel picker = new BattlyWorldsPanel(activity, R.string.battlyworlds_report,
                R.drawable.battlyworlds_report_flag, 486);
        TextView room = picker.action(R.string.battlyworlds_report_room, R.drawable.bui_globe, false);
        room.setOnClickListener(v -> {
            picker.dismiss();
            showReport(activity, null);
        });
        picker.body.addView(room, picker.full(5));
        String ownId = BattlyWorldsRealtimeClient.getCurrentUserId();
        for (BattlyWorldsRealtimeClient.Member member : BattlyWorldsRealtimeClient.getMembers()) {
            if (member.userId.equals(ownId)) continue;
            LinearLayout row = picker.user(member.username);
            Runnable report = () -> {
                picker.dismiss();
                showReport(activity, member);
            };
            row.addView(picker.iconButton(R.drawable.battlyworlds_report_flag,
                    R.string.battlyworlds_report, report));
            row.setOnClickListener(v -> report.run());
            picker.body.addView(row);
        }
        picker.show();
    }

    private static void chooseCategory(Activity activity, TextView category, String[] labels) {
        BattlyWorldsPanel picker = new BattlyWorldsPanel(activity, R.string.battlyworlds_report,
                R.drawable.battlyworlds_report_flag, 424);
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            boolean selected = index == (int) category.getTag();
            TextView option = picker.action(0, selected ? R.drawable.bui_check : 0, selected);
            option.setSelected(selected);
            option.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            option.setText(labels[index]);
            option.setOnClickListener(v -> {
                category.setTag(index);
                category.setText(labels[index]);
                picker.dismiss();
            });
            picker.body.addView(option, picker.full(5));
        }
        picker.show();
    }

    static void showReport(Activity activity, BattlyWorldsRealtimeClient.Member target) {
        String code = BattlyWorldsRealtimeClient.getRoomCode();
        String token = BattlyWorldsInvites.getBattlyToken(activity);
        if (code.isEmpty() || token.isEmpty()) return;
        BattlyWorldsPanel dialog = new BattlyWorldsPanel(activity, R.string.battlyworlds_report,
                R.drawable.battlyworlds_report_flag, 520);
        TextView subject = dialog.text(R.string.battlyworlds_report_room, 13, LauncherUi.MINT);
        if (target != null) subject.setText(target.username);
        dialog.body.addView(subject, dialog.full(4));
        String[] labels = activity.getResources().getStringArray(R.array.battlyworlds_report_categories);
        TextView category = dialog.action(0, 0, false);
        category.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        category.setCompoundDrawablesRelative(null, null,
                LauncherUi.icon(activity, R.drawable.bui_chevron_down, 16, LauncherUi.MUTED), null);
        category.setTag(0);
        category.setText(labels[0]);
        category.setOnClickListener(v -> chooseCategory(activity, category, labels));
        dialog.body.addView(category, dialog.full(7));

        EditText details = dialog.field(R.string.battlyworlds_report_description, 0);
        details.setSingleLine(false);
        details.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        details.setGravity(Gravity.START | Gravity.TOP);
        details.setMinLines(3);
        details.setMaxLines(7);
        details.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        dialog.body.addView(details, dialog.full(8));
        dialog.body.addView(dialog.text(R.string.battlyworlds_report_privacy, 12, LauncherUi.MUTED),
                dialog.full(7));

        dialog.cancelAction();
        dialog.footerAction(R.string.battlyworlds_report_send, R.drawable.battlyworlds_report_flag, true, () -> {
            String description = details.getText().toString().trim();
            if (description.length() < 10) {
                details.setError(activity.getString(R.string.battlyworlds_report_minimum));
                return;
            }
            String[] keys = {"harassment", "hate", "cheating", "inappropriate", "privacy", "other"};
            String categoryId = keys[(int) category.getTag()];
            dialog.setSubmitting(true);
            category.setEnabled(false);
            details.setEnabled(false);
            new Thread(() -> {
                try {
                    JSONObject body = new JSONObject();
                    body.put("roomCode", code);
                    body.put("category", categoryId);
                    body.put("description", description);
                    body.put("platform", "mobile");
                    if (target != null) body.put("targetUserId", target.userId);
                    JsonObject result = BattlyWorldsInvites.postJson(BASE + "/reports", token, body);
                    if (!result.has("id")) {
                        throw new IllegalStateException(result.has("message") ? result.get("message").getAsString()
                                : activity.getString(R.string.battlyworlds_report_failed));
                    }
                    MAIN.post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        dialog.dismiss();
                        Toast.makeText(activity, activity.getString(R.string.battlyworlds_report_sent)
                                + " " + result.get("id").getAsString(), Toast.LENGTH_LONG).show();
                    });
                } catch (Exception error) {
                    MAIN.post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        dialog.setSubmitting(false);
                        category.setEnabled(true);
                        details.setEnabled(true);
                        details.setError(error.getMessage());
                    });
                }
            }, "Worlds-report").start();
        });
        dialog.show();
    }
}
