package net.kdt.pojavlaunch.battlyworlds;

import static net.kdt.pojavlaunch.battlyworlds.BattlyWorldsPanel.ACTIVE;
import static net.kdt.pojavlaunch.battlyworlds.BattlyWorldsPanel.DANGER;
import static net.kdt.pojavlaunch.battlyworlds.BattlyWorldsPanel.SURFACE;
import static net.kdt.pojavlaunch.utils.LauncherUi.MINT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MUTED;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsRealtimeClient.Member;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

final class BattlyWorldsVoiceDialog implements BattlyWorldsVoiceManager.Listener,
        BattlyWorldsRealtimeClient.PartyInviteListener {
    private final Activity activity;
    private final BattlyWorldsPanel dialog;
    private final LinearLayout participants;
    private final TextView empty;
    private final TextView connect;
    private final TextView microphone;
    private final TextView deafen;
    private final TextView roomMode;
    private final TextView partyMode;
    private final TextView modeDescription;
    private final TextView description;
    private final NumberFormat percent = NumberFormat.getPercentInstance();

    BattlyWorldsVoiceDialog(Activity activity) {
        this.activity = activity;
        dialog = new BattlyWorldsPanel(activity, R.string.battlyworlds_voice_title,
                R.drawable.ic_battly_mic, 650);
        dialog.tool(R.drawable.battlyworlds_report_flag, R.string.battlyworlds_report,
                () -> BattlyWorldsModeration.chooseReport(activity));
        dialog.tool(R.drawable.bui_settings, R.string.battlyworlds_voice_overlay_settings,
                this::showOverlaySettings);

        LinearLayout modes = dialog.row();
        roomMode = dialog.action(R.string.battlyworlds_voice_room_mode, R.drawable.bui_globe, false);
        partyMode = dialog.action(R.string.battlyworlds_voice_party_mode, R.drawable.bui_users_round, false);
        modes.addView(roomMode, dialog.weight(0));
        modes.addView(partyMode, dialog.weight(6));
        dialog.body.addView(modes, dialog.full(4));
        modeDescription = dialog.text(0, 12, MUTED);
        dialog.body.addView(modeDescription, dialog.full(6));

        connect = dialog.action(R.string.battlyworlds_voice_join, R.drawable.ic_social_join, true);
        microphone = dialog.action(R.string.battlyworlds_voice_mute, R.drawable.ic_battly_mic, false);
        deafen = dialog.action(R.string.battlyworlds_voice_deafen, R.drawable.ic_battly_headphones, false);
        LinearLayout actions = dialog.row();
        if (dialog.narrow()) dialog.body.addView(connect, dialog.full(8));
        else actions.addView(connect, dialog.weight(0));
        actions.addView(microphone, dialog.weight(dialog.narrow() ? 0 : 6));
        actions.addView(deafen, dialog.weight(6));
        dialog.body.addView(actions, dialog.full(8));
        description = dialog.text(0, 12, MUTED);
        dialog.body.addView(description, dialog.full(7));

        TextView heading = dialog.text(R.string.battlyworlds_voice_participants, 14, Color.WHITE);
        LauncherUi.title(heading);
        dialog.body.addView(heading, dialog.full(12));
        participants = dialog.column();
        dialog.body.addView(participants, dialog.full(0));
        empty = dialog.text(R.string.battlyworlds_voice_no_participants, 13, MUTED);
        dialog.body.addView(empty, dialog.full(5));

        connect.setOnClickListener(v -> {
            if (BattlyWorldsVoiceManager.isJoined()) BattlyWorldsVoiceManager.leave();
            else BattlyWorldsVoiceManager.join(activity);
        });
        microphone.setOnClickListener(v -> BattlyWorldsVoiceManager.setMuted(
                !BattlyWorldsVoiceManager.isMuted()));
        deafen.setOnClickListener(v -> BattlyWorldsVoiceManager.setDeafened(
                !BattlyWorldsVoiceManager.isDeafened()));
        roomMode.setOnClickListener(v -> switchToRoom());
        partyMode.setOnClickListener(v -> showPartySelector());
        dialog.setOnDismissListener(ignored -> {
            BattlyWorldsVoiceManager.removeListener(this);
            BattlyWorldsRealtimeClient.removeListener(this);
        });
    }

    void show() {
        dialog.show();
        BattlyWorldsVoiceManager.addListener(this);
        BattlyWorldsRealtimeClient.addListener(this);
        refresh();
    }

    @Override public void onVoiceChanged() { activity.runOnUiThread(this::refresh); }
    @Override public void onVoiceError(String message) {
        activity.runOnUiThread(() -> Toast.makeText(activity, message, Toast.LENGTH_LONG).show());
    }
    @Override public void onMembersChanged(List<Member> members) {
        activity.runOnUiThread(() -> renderMembers(members));
    }
    @Override public void onVoiceChannelChanged(String voiceChannel) {
        activity.runOnUiThread(this::refresh);
    }
    @Override public void onVoicePartyInvite(String partyId, String fromUsername) {
        activity.runOnUiThread(() -> showPartyInvite(partyId, fromUsername));
    }

    private void refresh() {
        if (!dialog.isShowing()) return;
        boolean joined = BattlyWorldsVoiceManager.isJoined();
        boolean joining = BattlyWorldsVoiceManager.isJoining();
        boolean muted = BattlyWorldsVoiceManager.isMuted();
        boolean deafened = BattlyWorldsVoiceManager.isDeafened();
        boolean busy = BattlyWorldsVoiceManager.isGameMicrophoneBusy();
        description.setVisibility(busy || !joined ? View.VISIBLE : View.GONE);
        description.setText(busy ? R.string.battlyworlds_voice_game_microphone : R.string.battlyworlds_voice_description);
        description.setTextColor(busy ? DANGER : MUTED);
        updateAction(connect, joined ? R.string.battlyworlds_voice_leave
                        : joining ? R.string.battlyworlds_voice_connecting : R.string.battlyworlds_voice_join,
                joined ? R.drawable.ic_close_white : R.drawable.ic_social_join,
                joined ? SURFACE : MINT, joined ? DANGER : 0xff0b2021);
        connect.setEnabled(!joining);
        connect.setAlpha(joining ? 0.65f : 1f);
        updateAction(microphone, muted ? R.string.battlyworlds_voice_unmute : R.string.battlyworlds_voice_mute,
                muted ? R.drawable.ic_battly_mic_off : R.drawable.ic_battly_mic, SURFACE, muted ? DANGER : Color.WHITE);
        updateAction(deafen, deafened ? R.string.battlyworlds_voice_undeafen : R.string.battlyworlds_voice_deafen,
                R.drawable.ic_battly_headphones, SURFACE, deafened ? DANGER : Color.WHITE);
        microphone.setEnabled(joined);
        deafen.setEnabled(joined);
        microphone.setAlpha(joined ? 1f : 0.45f);
        deafen.setAlpha(joined ? 1f : 0.45f);
        boolean inParty = !"room".equals(BattlyWorldsRealtimeClient.getCurrentVoiceChannel());
        selectMode(roomMode, R.drawable.bui_globe, !inParty);
        selectMode(partyMode, R.drawable.bui_users_round, inParty);
        roomMode.setEnabled(joined && inParty);
        partyMode.setEnabled(joined);
        modeDescription.setText(inParty ? R.string.battlyworlds_voice_party_active
                : R.string.battlyworlds_voice_room_active);
        renderMembers(BattlyWorldsRealtimeClient.getMembers());
    }

    private void updateAction(TextView button, int label, int icon, int fill, int ink) {
        if (Integer.valueOf(label).equals(button.getTag())) return;
        button.setTag(label);
        button.setText(label);
        dialog.style(button, icon, fill, ink);
    }

    private void selectMode(TextView button, int icon, boolean selected) {
        if (button.isSelected() == selected) return;
        button.setSelected(selected);
        dialog.style(button, icon, selected ? ACTIVE : SURFACE, selected ? MINT : Color.WHITE);
    }

    // Speaking events arrive during slider gestures. Keep each row attached while its user stays put.
    private void renderMembers(List<Member> members) {
        if (!dialog.isShowing()) return;
        String ownId = BattlyWorldsRealtimeClient.getCurrentUserId();
        String channel = BattlyWorldsRealtimeClient.getCurrentVoiceChannel();
        int index = 0;
        for (Member member : members) {
            if (member.userId.equals(ownId) || !member.voiceConnected || !channel.equals(member.voiceChannel)) continue;
            MemberRow row = (MemberRow) participants.getChildAt(index);
            if (row == null || !row.id.equals(member.userId)) {
                if (row != null) participants.removeViewAt(index);
                row = new MemberRow(member);
                participants.addView(row, index, dialog.full(6));
            }
            row.bind(member);
            index++;
        }
        if (index < participants.getChildCount()) {
            participants.removeViews(index, participants.getChildCount() - index);
        }
        empty.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
    }

    private final class MemberRow extends LinearLayout {
        final String id;
        final TextView name;
        final ImageView avatar;
        final SeekBar volume;
        final SwitchCompat silence;
        final TextView value;
        boolean tracking;

        MemberRow(Member member) {
            super(BattlyWorldsVoiceDialog.this.activity);
            id = member.userId;
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(9), dp(4), dp(4), dp(4));
            setBackground(LauncherUi.shape(activity, SURFACE, 0, 6));
            avatar = new ImageView(activity);
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setBackground(LauncherUi.shape(activity, BattlyWorldsPanel.LINE, 0, 6));
            avatar.setClipToOutline(true);
            BattlyWorldsAvatarLoader.load(avatar, member.username);
            addView(avatar, dp(36), dp(36));
            LinearLayout info = dialog.column();
            addView(info, dialog.weight(9));
            LinearLayout identity = dialog.row();
            name = LauncherUi.label(activity, member.username, 14, Color.WHITE);
            identity.addView(name, dialog.weight(0));
            silence = dialog.toggle(R.string.battlyworlds_voice_silence_user);
            silence.setChecked(BattlyWorldsVoiceManager.isUserSilenced(id));
            silence.setOnCheckedChangeListener((button, checked) -> {
                if (checked != BattlyWorldsVoiceManager.isUserSilenced(id)) {
                    BattlyWorldsVoiceManager.setUserSilenced(id, checked);
                }
            });
            if (dialog.narrow()) {
                silence.setContentDescription(silence.getText());
                silence.setText(null);
            }
            identity.addView(silence);
            identity.addView(dialog.iconButton(R.drawable.battlyworlds_report_flag, R.string.battlyworlds_report,
                    () -> BattlyWorldsModeration.showReport(activity, member)));
            info.addView(identity);
            LinearLayout mixer = dialog.row();
            volume = dialog.slider(100);
            volume.setContentDescription(member.username);
            value = dialog.text(0, 12, MINT);
            value.setMinWidth(dp(46));
            value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int level, boolean fromUser) {
                    value.setText(percent.format(level / 100d));
                    if (fromUser) BattlyWorldsVoiceManager.setUserVolume(id, level);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) { tracking = true; }
                @Override public void onStopTrackingTouch(SeekBar bar) { tracking = false; }
            });
            mixer.addView(volume, new LayoutParams(0, dp(36), 1f));
            mixer.addView(value);
            mixer.setPadding(0, 0, dp(10), 0);
            info.addView(mixer);
        }

        void bind(Member member) {
            boolean speaking = BattlyWorldsVoiceManager.isUserSpeaking(id);
            name.setTextColor(speaking ? MINT : Color.WHITE);
            name.setText(member.muted ? activity.getString(R.string.battlyworlds_invite_friend_row,
                    member.username, activity.getString(R.string.battlyworlds_voice_muted)) : member.username);
            if (speaking != avatar.isActivated()) {
                avatar.setActivated(speaking);
                setBackground(LauncherUi.shape(activity, SURFACE, speaking ? MINT : 0, 6));
            }
            silence.setEnabled(BattlyWorldsVoiceManager.isJoined());
            silence.setChecked(BattlyWorldsVoiceManager.isUserSilenced(id));
            if (!tracking) {
                volume.setProgress(BattlyWorldsVoiceManager.getUserVolume(id));
                value.setText(percent.format(volume.getProgress() / 100d));
            }
        }
    }

    private int dp(int value) {
        return dialog.dp(value);
    }

    private void switchToRoom() {
        BattlyWorldsRealtimeClient.switchToRoomVoice((success, value) -> activity.runOnUiThread(() -> {
            if (!success) Toast.makeText(activity, R.string.battlyworlds_voice_party_error,
                    Toast.LENGTH_LONG).show();
            refresh();
        }));
    }

    private void showPartySelector() {
        List<Member> available = new ArrayList<>();
        String ownId = BattlyWorldsRealtimeClient.getCurrentUserId();
        for (Member member : BattlyWorldsRealtimeClient.getMembers()) {
            if (!member.userId.equals(ownId)) available.add(member);
        }
        if (available.isEmpty()) {
            Toast.makeText(activity, R.string.battlyworlds_voice_party_empty, Toast.LENGTH_LONG).show();
            return;
        }
        BattlyWorldsPanel picker = new BattlyWorldsPanel(activity, R.string.battlyworlds_voice_party_create,
                R.drawable.bui_users_round, 486);
        List<String> ids = new ArrayList<>();
        for (Member member : available) {
            LinearLayout row = picker.user(member.username);
            CheckBox selected = new CheckBox(activity);
            selected.setContentDescription(member.username);
            selected.setButtonTintList(ColorStateList.valueOf(MINT));
            selected.setOnCheckedChangeListener((button, checked) -> {
                if (checked) ids.add(member.userId);
                else ids.remove(member.userId);
                row.setBackground(LauncherUi.shape(activity, checked ? ACTIVE : SURFACE, checked ? MINT : 0, 6));
            });
            row.addView(selected);
            row.setOnClickListener(v -> selected.toggle());
            picker.body.addView(row);
        }
        picker.cancelAction();
        picker.confirm(R.string.battlyworlds_voice_party_invite, () ->
                BattlyWorldsRealtimeClient.createVoiceParty(ids, (success, value) ->
                        activity.runOnUiThread(() -> {
                            Toast.makeText(activity, success
                                            ? R.string.battlyworlds_voice_party_created
                                            : R.string.battlyworlds_voice_party_error,
                                    Toast.LENGTH_LONG).show();
                            refresh();
                        })));
        picker.show();
    }

    private void showPartyInvite(String partyId, String fromUsername) {
        BattlyWorldsPanel invite = new BattlyWorldsPanel(activity, R.string.battlyworlds_voice_party_invitation,
                R.drawable.bui_users_round, 450);
        invite.message(activity.getString(R.string.battlyworlds_voice_party_invitation_message, fromUsername));
        invite.cancelAction();
        invite.confirm(R.string.battlyworlds_voice_party_join, () ->
                BattlyWorldsRealtimeClient.joinVoiceParty(partyId, (success, value) ->
                        activity.runOnUiThread(() -> {
                            if (!success) Toast.makeText(activity, R.string.battlyworlds_voice_party_error,
                                    Toast.LENGTH_LONG).show();
                            refresh();
                        })));
        invite.show();
    }

    private void showOverlaySettings() {
        BattlyWorldsPanel settings = new BattlyWorldsPanel(activity,
                R.string.battlyworlds_voice_overlay_settings, R.drawable.bui_sliders_horizontal, 538);
        settings.body.addView(settings.text(R.string.battlyworlds_voice_overlay_drag_help, 13, MUTED),
                settings.full(4));
        LinearLayout opacityRow = settings.row();
        TextView opacityLabel = settings.text(R.string.battlyworlds_voice_overlay_opacity, 13, Color.WHITE);
        TextView opacityValue = settings.text(0, 13, MINT);
        opacityRow.addView(opacityLabel, settings.weight(0));
        opacityRow.addView(opacityValue);
        settings.body.addView(opacityRow, settings.full(8));
        SeekBar opacity = settings.slider(75);
        opacity.setContentDescription(opacityLabel.getText());
        int current = BattlyWorldsPreferences.getVoiceOverlayOpacity(activity);
        opacity.setProgress(current - 25);
        opacityValue.setText(percent.format(current / 100d));
        FrameLayout editor = BattlyWorldsVoiceOverlay.createPositionEditor(activity,
                activity.getString(R.string.battlyworlds_voice_overlay_preview));
        editor.setBackground(LauncherUi.shape(activity, SURFACE, BattlyWorldsPanel.LINE, 6));
        View preview = editor.getChildAt(0);
        preview.setAlpha(current / 100f);
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = progress + 25;
                opacityValue.setText(percent.format(value / 100d));
                preview.setAlpha(value / 100f);
                if (fromUser) {
                    BattlyWorldsPreferences.setVoiceOverlayOpacity(activity, value);
                    BattlyWorldsVoiceOverlay.refreshAppearance(activity);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        settings.body.addView(opacity, ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
        int height = Math.max(108, Math.min(190,
                activity.getResources().getConfiguration().screenHeightDp - 224));
        settings.body.addView(editor, ViewGroup.LayoutParams.MATCH_PARENT, dp(height));
        settings.footerAction(R.string.battlyworlds_voice_overlay_reset, R.drawable.bui_rotate_ccw,
                false, () -> {
                    BattlyWorldsVoiceOverlay.resetPosition(activity);
                    settings.dismiss();
                });
        settings.done();
        settings.show();
    }
}
