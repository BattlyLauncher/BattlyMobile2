package net.kdt.pojavlaunch.battlyworlds;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;

import com.google.gson.JsonObject;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyRewardedInterstitialHelper;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_IGNORE_NOTCH;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class BattlyWorldsDialog {
    private static final int TEXT_MAIN = 0xffffffff;
    private static final int TEXT_MUTED = LauncherUi.MUTED;
    private static final int ACCENT = LauncherUi.MINT;
    private static final String PLUS_URL = "https://battlylauncher.com/plus"
            + "?utm_source=battly_worlds_mobile&utm_medium=app&utm_campaign=plus_invites_50";

    private final Activity mActivity;
    private final boolean mAutoHost;
    private final BattlyWorldsPanel mDialog;
    private BattlyWorldsPanel mSharePanel;
    private final TextView mStatus;
    private final TextView mResult;
    private final TextView mHint;
    private final TextView mPlanSummary;
    private final TextView mInviteButton;
    private final TextView mShareButton;
    private final TextView mJoinButton;
    private final TextView mHostButton;
    private final TextView mDisconnectButton;
    private final ImageButton mCopyButton;
    private final SwitchCompat mPublicRoomToggle;
    private final LinearLayout mRoomActions;
    private final TextView mReport;
    private JsonObject mCurrentState;
    private String mHostRealCode = "";
    private String mHostShortCode = "";
    private boolean mAutoHostConsumed;
    private boolean mShortCodeLoading;
    private String mInventoryError;
    private List<String> mSharedFiles = Collections.emptyList();
    private boolean mRoomPublic;
    private boolean mUpdatingVisibility;
    private boolean mBusy;

    private final BattlyWorldsManager.StateListener mStateListener = state -> {
        mCurrentState = state;
        refreshState();
    };

    public BattlyWorldsDialog(Activity activity) {
        this(activity, false);
    }

    public BattlyWorldsDialog(Activity activity, boolean autoHost) {
        mActivity = activity;
        mAutoHost = autoHost;

        mDialog = new BattlyWorldsPanel(activity, R.string.bui_worlds, R.drawable.bui_globe, 624);
        mDialog.tool(R.drawable.ic_battly_mic, R.string.battlyworlds_voice_title,
                () -> new BattlyWorldsVoiceDialog(mActivity).show());
        mDialog.tool(R.drawable.ic_battly_logs_line, R.string.battlyworlds_logs, this::showLogs);
        LinearLayout body = mDialog.body;

        LinearLayout status = mDialog.row();
        mStatus = mDialog.text(0, 16, TEXT_MAIN);
        LauncherUi.title(mStatus);
        status.addView(mStatus, mDialog.weight(0));
        mPublicRoomToggle = mDialog.toggle(R.string.battlyworlds_room_private_short);
        mPublicRoomToggle.setEnabled(false);
        mPublicRoomToggle.setOnCheckedChangeListener((button, checked) -> {
            if (mUpdatingVisibility) return;
            updateRoomVisibility(checked);
        });
        body.addView(status, mDialog.full(4));
        if (mDialog.narrow()) body.addView(mPublicRoomToggle, mDialog.full(0));
        else status.addView(mPublicRoomToggle);

        LinearLayout details = mDialog.row();
        details.setBackground(LauncherUi.shape(activity, BattlyWorldsPanel.SURFACE, 0, 6));
        details.setPadding(dp(12), dp(4), dp(4), dp(4));
        details.setMinimumHeight(dp(44));
        mResult = mDialog.text(0, 14, TEXT_MUTED);
        mResult.setTextIsSelectable(true);
        details.addView(mResult, mDialog.weight(0));
        mCopyButton = mDialog.iconButton(R.drawable.ic_battly_copy_line,
                R.string.global_copy, this::copyCurrentResult);
        mCopyButton.setColorFilter(ACCENT);
        details.addView(mCopyButton);
        body.addView(details, mDialog.full(5));

        mHint = mDialog.text(R.string.battlyworlds_tip_simple, 13, TEXT_MUTED);
        body.addView(mHint, mDialog.full(7));

        mRoomActions = mDialog.row();
        mInviteButton = mDialog.action(R.string.battlyworlds_invite_friend, R.drawable.ic_social_add, true);
        mShareButton = mDialog.action(R.string.battlyworlds_share, R.drawable.bui_share_2, false);
        mInviteButton.setOnClickListener(v -> askInviteFriend());
        mShareButton.setOnClickListener(v -> shareCurrentInvite());
        mRoomActions.addView(mInviteButton, mDialog.weight(0));
        mRoomActions.addView(mShareButton, mDialog.weight(8));
        body.addView(mRoomActions, mDialog.full(10));

        LinearLayout actions = mDialog.row();
        mJoinButton = mDialog.action(R.string.battlyworlds_join_code, R.drawable.ic_social_join, false);
        mHostButton = mDialog.action(R.string.battlyworlds_host, R.drawable.bui_globe, true);
        mDisconnectButton = mDialog.action(R.string.battlyworlds_disconnect, R.drawable.ic_close_white, false);
        mDisconnectButton.setTextColor(BattlyWorldsPanel.DANGER);
        mJoinButton.setOnClickListener(v -> askJoinCode());
        mHostButton.setOnClickListener(v -> startHost());
        mDisconnectButton.setOnClickListener(v -> disconnectRoom());
        actions.addView(mJoinButton, mDialog.weight(0));
        actions.addView(mHostButton, mDialog.weight(8));
        actions.addView(mDisconnectButton, mDialog.weight(0));
        mReport = mDialog.action(R.string.battlyworlds_report, R.drawable.battlyworlds_report_flag, false);
        mReport.setOnClickListener(v -> BattlyWorldsModeration.chooseReport(mActivity));
        actions.addView(mReport, mDialog.weight(8));
        body.addView(actions, mDialog.full(8));

        mPlanSummary = mDialog.text(0, 12, TEXT_MUTED);
        mPlanSummary.setPadding(dp(10), dp(9), dp(10), dp(9));
        mPlanSummary.setBackground(LauncherUi.shape(activity, BattlyWorldsPanel.SURFACE, 0, 6));
        mPlanSummary.setCompoundDrawablesRelative(LauncherUi.icon(activity, R.drawable.logo, 22, 0),
                null, LauncherUi.icon(activity, R.drawable.bui_chevron_right, 16, TEXT_MUTED), null);
        mPlanSummary.setCompoundDrawablePadding(dp(9));
        mPlanSummary.setOnClickListener(v -> openPlusSubscription());
        body.addView(mPlanSummary, mDialog.full(10));
        mDialog.setOnDismissListener(dialog -> {
            if (mSharePanel != null) mSharePanel.dismiss();
            BattlyWorldsManager.removeStateListener(mStateListener);
        });
    }

    public void show() {
        if (!BattlyWorldsInvites.isBattlyLoggedIn(mActivity)) {
            Toast.makeText(mActivity, R.string.battlyworlds_login_required, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            BattlyWorldsManager.initialize(mActivity);
            BattlyWorldsManager.attachActivity(mActivity);
            BattlyWorldsInvites.heartbeat(mActivity);
            PojavApplication.sExecutorService.execute(() -> {
                BattlyWorldsInvites.refreshEntitlements(mActivity);
                Tools.MAIN_HANDLER.post(this::refreshState);
            });
            BattlyWorldsManager.addStateListener(mStateListener);
            refreshState();
            mDialog.show();
            Window window = mDialog.getWindow();
            if (window != null) {
                centerDialogWindow(window);
            }
            if (mAutoHost && !mAutoHostConsumed) {
                mAutoHostConsumed = true;
                Tools.MAIN_HANDLER.postDelayed(this::startHost, 250);
            }
        } catch (Throwable throwable) {
            Tools.showError(mActivity, throwable);
        }
    }

    private void startHost() {
        if (mBusy || BattlyWorldsManager.getHostCode(mCurrentState) != null) return;
        setBusy(true);
        new Thread(() -> {
            try {
                BattlyWorldsInvites.refreshEntitlements(mActivity);
                List<String> nodes = BattlyWorldsNodeList.fetch(mActivity);
                Tools.MAIN_HANDLER.post(() -> {
                    try {
                        BattlyWorldsManager.setWaiting(mActivity, true);
                        BattlyWorldsManager.startHost(getPlayerName(), nodes);
                    } catch (Throwable throwable) {
                        Tools.showError(mActivity, throwable);
                    } finally {
                        setBusy(false);
                    }
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Tools.showError(mActivity, throwable);
                });
            }
        }, "BattlyWorlds Host").start();
    }


    private void disconnectRoom() {
        if (mBusy) return;
        setBusy(true);
        BattlyWorldsInvites.stopPublicRoomHeartbeat();
        BattlyWorldsManager.setWaiting(mActivity, true);
        mCurrentState = null;
        mHostRealCode = "";
        mHostShortCode = "";
        mInventoryError = null;
        mRoomPublic = false;
        setBusy(false);
    }

    private void askJoinCode() {
        BattlyWorldsPanel dialog = new BattlyWorldsPanel(mActivity, R.string.battlyworlds_join_code,
                R.drawable.ic_social_join, 430);
        EditText input = dialog.field(R.string.bw_link_hint, R.drawable.bui_globe);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        dialog.body.addView(input, dialog.full(6));
        dialog.cancelAction();
        TextView join = dialog.footerAction(R.string.battlyworlds_join, R.drawable.ic_social_join, true, () -> {
            String code = input.getText().toString().trim();
            String linkedCode = BattlyWorldsInviteLink.parse(code);
            if (linkedCode != null) {
                dialog.dismiss();
                BattlyWorldsInvites.confirmLink(mActivity, linkedCode, () -> startGuest(linkedCode));
                return;
            }
            if (!BattlyWorldsInvites.looksLikeShortCode(code)
                    && (code.regionMatches(true, 0, "https:", 0, 6)
                    || code.regionMatches(true, 0, "http:", 0, 5)
                    || BattlyWorldsManager.parseRoomCode(code) == null)) {
                input.setError(mActivity.getString(R.string.battlyworlds_invalid_code));
                return;
            }
            dialog.dismiss();
            startGuest(code);
        });
        input.setOnEditorActionListener((view, action, event) ->
                action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE && join.performClick());
        dialog.setOnShowListener(d -> {
            input.requestFocus();
            InputMethodManager imm = (InputMethodManager) mActivity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
        dialog.show();
    }

    private void startGuest(String code) {
        setBusy(true);
        new Thread(() -> {
            try {
                final String shortCode = BattlyWorldsInvites.looksLikeShortCode(code)
                        ? code.trim().toUpperCase(java.util.Locale.ROOT) : "";
                String resolvedCode = BattlyWorldsInvites.resolveRoomCode(mActivity, code);
                BattlyWorldsInvites.refreshEntitlements(mActivity);
                List<String> nodes = BattlyWorldsNodeList.fetch(mActivity);
                Tools.MAIN_HANDLER.post(() -> {
                    try {
                        BattlyWorldsManager.setWaiting(mActivity, true);
                        boolean accepted = BattlyWorldsManager.join(resolvedCode, getPlayerName(), nodes);
                        if (!accepted) {
                            Toast.makeText(mActivity, R.string.battlyworlds_invalid_code, Toast.LENGTH_SHORT).show();
                        } else if (!shortCode.isEmpty()) {
                            BattlyWorldsManager.connectRealtime(mActivity, shortCode);
                        }
                    } catch (Throwable throwable) {
                        Tools.showError(mActivity, throwable);
                    } finally {
                        setBusy(false);
                    }
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Tools.showError(mActivity, throwable);
                });
            }
        }, "BattlyWorlds Guest").start();
    }

    private void askInviteFriend() {
        String roomCode = getPublicHostCode();
        if (roomCode == null || roomCode.trim().isEmpty()) {
            Toast.makeText(mActivity, R.string.battlyworlds_invite_no_room, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!BattlyWorldsInvites.isBattlyLoggedIn(mActivity)) {
            Toast.makeText(mActivity, R.string.battlyworlds_invite_login_required, Toast.LENGTH_SHORT).show();
            return;
        }

        setBusy(true);
        new Thread(() -> {
            try {
                List<BattlyWorldsInvites.Friend> friends = BattlyWorldsInvites.fetchFriends(mActivity);
                sortFriends(friends);
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    showFriendPicker(friends, roomCode);
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Tools.showError(mActivity, throwable);
                });
            }
        }, "BattlyWorlds Friends").start();
    }

    private void showFriendPicker(List<BattlyWorldsInvites.Friend> friends, String roomCode) {
        if (!mDialog.isShowing()) return;
        BattlyWorldsPanel dialog = new BattlyWorldsPanel(mActivity, R.string.battlyworlds_invite_friend,
                R.drawable.bui_users_round, 522);
        LinearLayout filters = dialog.row();
        EditText search = dialog.field(R.string.battlyworlds_search_friend_hint, R.drawable.bui_search);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        filters.addView(search, dialog.weight(0));
        TextView searchBattly = dialog.action(R.string.battlyworlds_search_action, 0, true);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchParams.setMarginStart(dp(8));
        filters.addView(searchBattly, searchParams);
        dialog.body.addView(filters, dialog.full(5));
        LinearLayout list = dialog.column();
        dialog.body.addView(list, dialog.full(4));

        Runnable updateList = () -> populateFriendRows(list, filterFriends(friends, search.getText().toString()), roomCode, dialog);
        search.addTextChangedListener(new SimpleTextWatcher(updateList));
        searchBattly.setOnClickListener(v -> {
            String query = search.getText().toString().trim();
            if (query.length() < 2) {
                Toast.makeText(mActivity, R.string.battlyworlds_search_friend_hint, Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            searchFriend(query);
        });
        search.setOnEditorActionListener((view, action, event) ->
                action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH && searchBattly.performClick());
        updateList.run();
        dialog.show();
    }

    private void populateFriendRows(LinearLayout list, List<BattlyWorldsInvites.Friend> friends,
                                    String roomCode, BattlyWorldsPanel owner) {
        list.removeAllViews();
        if (friends.isEmpty()) {
            list.addView(owner.text(R.string.battlyworlds_invite_no_friends, 13, TEXT_MUTED), owner.full(12));
            return;
        }
        for (BattlyWorldsInvites.Friend friend : friends) {
            LinearLayout row = owner.user(friend.username);
            boolean online = isOnline(friend);
            TextView state = owner.text(online ? R.string.battlyworlds_friend_online
                    : R.string.battlyworlds_friend_offline, 12, online ? ACCENT : TEXT_MUTED);
            state.setPadding(dp(5), 0, dp(5), 0);
            state.setMaxWidth(dp(110));
            row.addView(state);
            Runnable invite = () -> {
                owner.dismiss();
                sendFriendInvite(friend, roomCode);
            };
            ImageButton send = owner.iconButton(R.drawable.ic_social_add,
                    R.string.battlyworlds_invite_friend, invite);
            send.setColorFilter(ACCENT);
            row.addView(send);
            row.setOnClickListener(v -> invite.run());
            list.addView(row);
        }
    }

    private void searchFriend(String query) {
        setBusy(true);
        new Thread(() -> {
            try {
                List<BattlyWorldsInvites.UserSearchResult> users = BattlyWorldsInvites.searchUsers(mActivity, query);
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    showUserSearchResults(users);
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Tools.showError(mActivity, throwable);
                });
            }
        }, "BattlyWorlds Search Friend").start();
    }

    private void showUserSearchResults(List<BattlyWorldsInvites.UserSearchResult> users) {
        if (users == null || users.isEmpty()) {
            Toast.makeText(mActivity, R.string.battlyworlds_search_no_results, Toast.LENGTH_SHORT).show();
            return;
        }

        if (!mDialog.isShowing()) return;
        BattlyWorldsPanel dialog = new BattlyWorldsPanel(mActivity, R.string.battlyworlds_search_friend,
                R.drawable.bui_search, 488);
        for (BattlyWorldsInvites.UserSearchResult user : users) {
            LinearLayout row = dialog.user(user.username);
            Runnable request = () -> {
                dialog.dismiss();
                askSendFriendRequest(user.username);
            };
            row.addView(dialog.iconButton(R.drawable.ic_social_add,
                    R.string.battlyworlds_friend_request_title, request));
            row.setOnClickListener(v -> request.run());
            dialog.body.addView(row);
        }
        dialog.show();
    }

    private void askSendFriendRequest(String username) {
        BattlyWorldsPanel dialog = new BattlyWorldsPanel(mActivity, R.string.battlyworlds_friend_request_title,
                R.drawable.ic_social_add, 420);
        dialog.message(mActivity.getString(R.string.battlyworlds_friend_request_message, username));
        dialog.cancelAction();
        dialog.confirm(android.R.string.ok, () -> sendFriendRequest(username));
        dialog.show();
    }

    private void sendFriendRequest(String username) {
        setBusy(true);
        new Thread(() -> {
            try {
                BattlyWorldsInvites.sendFriendRequest(mActivity, username);
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Toast.makeText(mActivity,
                            mActivity.getString(R.string.battlyworlds_friend_request_sent, username),
                            Toast.LENGTH_SHORT).show();
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Tools.showError(mActivity, throwable);
                });
            }
        }, "BattlyWorlds Friend Request").start();
    }

    private void sendFriendInvite(BattlyWorldsInvites.Friend friend, String roomCode) {
        setBusy(true);
        new Thread(() -> {
            try {
                BattlyWorldsInvites.sendInvite(mActivity, friend.username, roomCode, BattlyWorldsInvites.getHostVersion());
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Toast.makeText(mActivity,
                            mActivity.getString(R.string.battlyworlds_invite_sent, friend.username),
                            Toast.LENGTH_SHORT).show();
                });
            } catch (BattlyWorldsInvites.InviteLimitException limit) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    showInviteLimitDialog(friend, roomCode, limit);
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Tools.showError(mActivity, throwable);
                });
            }
        }, "BattlyWorlds Send Invite").start();
    }

    private void showInviteLimitDialog(BattlyWorldsInvites.Friend friend, String roomCode,
                                       BattlyWorldsInvites.InviteLimitException limit) {
        boolean exhausted = !limit.canUnlockWithAd || limit.rewardedInvitesRemaining <= 0;
        BattlyWorldsPanel dialog = new BattlyWorldsPanel(mActivity, exhausted
                ? R.string.battlyworlds_rewarded_limit_title : R.string.battlyworlds_rewarded_invite_title,
                R.drawable.bui_users_round, 496);
        dialog.message(exhausted ? mActivity.getString(R.string.battlyworlds_rewarded_limit_exhausted)
                : mActivity.getString(R.string.battlyworlds_rewarded_invite_message, limit.rewardedInvitesRemaining));
        dialog.cancelAction();
        if (exhausted) {
            dialog.confirm(R.string.battlyworlds_plus_subscribe, this::openPlusSubscription);
        } else {
            TextView plus = dialog.action(R.string.battlyworlds_plus_subscribe, R.drawable.bui_sparkles, false);
            plus.setOnClickListener(v -> {
                dialog.dismiss();
                openPlusSubscription();
            });
            dialog.body.addView(plus, dialog.full(10));
            dialog.confirm(R.string.battlyworlds_rewarded_watch_ad, () -> showRewardedInviteAd(friend, roomCode));
        }
        dialog.show();
    }

    private void showRewardedInviteAd(BattlyWorldsInvites.Friend friend, String roomCode) {
        setBusy(true);
        BattlyRewardedInterstitialHelper.loadAndShow(
                mActivity,
                mActivity.getString(R.string.battly_worlds_rewarded_interstitial_ad_unit_id),
                new BattlyRewardedInterstitialHelper.Callback() {
                    @Override
                    public void onRewardEarned() {
                        unlockAndRetryInvite(friend, roomCode);
                    }

                    @Override
                    public void onDismissedWithoutReward() {
                        setBusy(false);
                        Toast.makeText(mActivity,
                                R.string.battlyworlds_rewarded_not_completed,
                                Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onFailed(String message) {
                        setBusy(false);
                        BattlyWorldsPanel dialog = new BattlyWorldsPanel(mActivity,
                                R.string.battlyworlds_rewarded_ad_unavailable_title, R.drawable.bui_bell, 460);
                        dialog.message(mActivity.getString(R.string.battlyworlds_rewarded_ad_unavailable_message, message));
                        dialog.done();
                        dialog.show();
                    }
                }
        );
    }

    private void unlockAndRetryInvite(BattlyWorldsInvites.Friend friend, String roomCode) {
        new Thread(() -> {
            try {
                BattlyWorldsInvites.unlockRewardedInvite(mActivity, roomCode);
                BattlyWorldsInvites.sendInvite(mActivity, friend.username, roomCode,
                        BattlyWorldsInvites.getHostVersion());
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Toast.makeText(mActivity,
                            mActivity.getString(R.string.battlyworlds_rewarded_invite_sent,
                                    friend.username),
                            Toast.LENGTH_SHORT).show();
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setBusy(false);
                    Tools.showError(mActivity, throwable);
                });
            }
        }, "BattlyWorlds Rewarded Invite").start();
    }

    private void refreshState() {
        refreshPlanSummary();
        String hostCode = BattlyWorldsManager.getHostCode(mCurrentState);
        if (mSharePanel != null && !mHostRealCode.equals(hostCode)) mSharePanel.dismiss();
        String guestUrl = BattlyWorldsManager.getGuestUrl(mCurrentState);
        BattlyWorldsManager.Mode mode = BattlyWorldsManager.getMode();
        boolean hosting = mode == BattlyWorldsManager.Mode.HOST;
        boolean guest = mode == BattlyWorldsManager.Mode.GUEST;
        boolean waiting = mCurrentState != null && mCurrentState.has("state")
                && "waiting".equals(mCurrentState.get("state").getAsString());
        mHint.setVisibility(waiting ? View.GONE : View.VISIBLE);
        mHint.setOnClickListener(null);
        mHint.setTextColor(TEXT_MUTED);
        mStatus.setText(simpleStateTitle(hostCode, guestUrl));
        if (hostCode != null) {
            ensureShortHostCode(hostCode);
            String displayCode = getPublicHostCode();
            if (displayCode == null) {
                mResult.setText(mInventoryError != null ? mInventoryError
                        : mActivity.getString(R.string.worlds_content_scanning));
            } else {
                mResult.setText(mActivity.getString(R.string.battlyworlds_host_code_simple, displayCode));
            }
            mHint.setText(R.string.battlyworlds_host_hint_simple);
            if (mInventoryError != null) {
                mHint.setText(R.string.global_retry);
                mHint.setTextColor(ACCENT);
                mHint.setOnClickListener(v -> {
                    mInventoryError = null;
                    refreshState();
                });
            } else if (displayCode != null && !mSharedFiles.isEmpty()) {
                mHint.setText(mActivity.getString(R.string.worlds_view_inventory, mSharedFiles.size()));
                mHint.setTextColor(ACCENT);
                mHint.setOnClickListener(v -> WorldsContentPanel.host(mActivity, displayCode, mSharedFiles));
            }
            setRoomActionsEnabled(displayCode != null);
            mPublicRoomToggle.setEnabled(displayCode != null);
            mPublicRoomToggle.setVisibility(View.VISIBLE);
        } else if (guestUrl != null) {
            mResult.setText(R.string.battlyworlds_guest_connected_simple);
            mHint.setText(R.string.battlyworlds_guest_hint_simple);
            setRoomActionsEnabled(false);
            setPublicToggleState(false, false);
            mPublicRoomToggle.setVisibility(View.GONE);
        } else {
            mResult.setText(waiting ? mActivity.getString(R.string.battlyworlds_description_simple)
                    : BattlyWorldsManager.describeState(mActivity, mCurrentState));
            mHint.setText(R.string.battlyworlds_tip_simple);
            setRoomActionsEnabled(false);
            setPublicToggleState(false, false);
            mPublicRoomToggle.setVisibility(View.GONE);
        }
        mResult.setTextColor(hostCode != null ? ACCENT : TEXT_MUTED);
        mResult.setTextSize(hostCode != null ? 17 : 14);
        mResult.setTypeface(hostCode != null ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        mRoomActions.setVisibility(hostCode != null ? View.VISIBLE : View.GONE);
        mCopyButton.setVisibility(hostCode != null ? View.VISIBLE : View.GONE);
        mReport.setVisibility((hostCode != null || guest) && !BattlyWorldsRealtimeClient.getRoomCode().isEmpty()
                ? View.VISIBLE : View.GONE);
        mJoinButton.setVisibility(guest ? View.GONE : View.VISIBLE);
        mHostButton.setVisibility(guest || hostCode != null ? View.GONE : View.VISIBLE);
        mDisconnectButton.setVisibility(guest ? View.VISIBLE : View.GONE);
        mDisconnectButton.setEnabled(guest && !mBusy);
        mDisconnectButton.setAlpha(guest && !mBusy ? 1f : 0.45f);
        setHostEnabled(!mBusy && !hosting && !guest && hostCode == null && guestUrl == null);
    }

    private void refreshPlanSummary() {
        BattlyWorldsInvites.Entitlements entitlements = BattlyWorldsInvites.getCachedEntitlements();
        if (entitlements.plus) {
            mPlanSummary.setText(mActivity.getString(
                    R.string.battlyworlds_plus_summary,
                    entitlements.maxInvites,
                    entitlements.roomDurationHours));
        } else {
            String summary = mActivity.getString(
                    R.string.battlyworlds_free_summary,
                    entitlements.maxInvites,
                    entitlements.roomDurationHours);
            String upsell = mActivity.getString(R.string.battlyworlds_plus_upsell);
            SpannableStringBuilder combined = new SpannableStringBuilder(summary)
                    .append('\n')
                    .append(upsell);
            int upsellStart = summary.length() + 1;
            combined.setSpan(new ForegroundColorSpan(0xFFFFD95A), upsellStart,
                    combined.length(), 0);
            mPlanSummary.setText(combined);
        }
    }

    private void openPlusSubscription() {
        if (net.kdt.pojavlaunch.utils.BattlyPlayBilling.supported()) {
            net.kdt.pojavlaunch.utils.BattlyPlayBilling.open(mActivity, () -> {
                if (!mDialog.isShowing()) return;
                PojavApplication.sExecutorService.execute(() -> {
                    BattlyWorldsInvites.refreshEntitlements(mActivity.getApplicationContext());
                    Tools.MAIN_HANDLER.post(() -> {
                        if (mDialog.isShowing()) refreshPlanSummary();
                    });
                });
            });
            return;
        }
        try {
            mActivity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(PLUS_URL)));
        } catch (Throwable throwable) {
            Tools.showError(mActivity, throwable);
        }
    }

    private void ensureShortHostCode(String realCode) {
        if (realCode == null || mShortCodeLoading || realCode.equals(mHostRealCode)
                && (!mHostShortCode.isEmpty() || mInventoryError != null)) {
            return;
        }
        if (!realCode.equals(mHostRealCode)) {
            mHostRealCode = realCode;
            mHostShortCode = "";
            mInventoryError = null;
        }
        mShortCodeLoading = true;
        final String sourceCode = realCode;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                List<String> names = new ArrayList<>();
                String shortCode = BattlyWorldsInvites.createShortRoomCode(mActivity, sourceCode,
                        BattlyWorldsInvites.getHostVersion(), names);
                Tools.MAIN_HANDLER.post(() -> {
                    mShortCodeLoading = false;
                    if (sourceCode.equals(mHostRealCode)) {
                        mHostShortCode = shortCode;
                        mSharedFiles = names;
                        BattlyWorldsManager.connectRealtime(mActivity, shortCode);
                        boolean publicAllowed = BattlyWorldsPreferences.isPublicListingAllowed(mActivity);
                        boolean makePublic = publicAllowed && BattlyWorldsPreferences.isDefaultPublic(mActivity);
                        setPublicToggleState(false, publicAllowed);
                        if (makePublic) updateRoomVisibility(true);
                        refreshState();
                    }
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    mShortCodeLoading = false;
                    if (sourceCode.equals(mHostRealCode)) {
                        mInventoryError = throwable.getMessage() == null
                                ? mActivity.getString(R.string.battlyworlds_short_code_failed) : throwable.getMessage();
                        refreshState();
                    }
                });
            }
        });
    }

    private String getPublicHostCode() {
        return mHostShortCode == null || mHostShortCode.trim().isEmpty() ? null : mHostShortCode;
    }

    private void setRoomActionsEnabled(boolean enabled) {
        mInviteButton.setEnabled(enabled);
        mInviteButton.setAlpha(enabled ? 1f : 0.45f);
        mShareButton.setEnabled(enabled);
        mShareButton.setAlpha(enabled ? 1f : 0.45f);
        mCopyButton.setEnabled(enabled);
        mCopyButton.setAlpha(enabled ? 1f : 0.45f);
    }

    private void updateRoomVisibility(boolean makePublic) {
        if (makePublic && !BattlyWorldsPreferences.isPublicListingAllowed(mActivity)) {
            setPublicToggleState(false, false);
            Toast.makeText(mActivity, R.string.battlyworlds_public_listing_disabled, Toast.LENGTH_SHORT).show();
            return;
        }
        String code = getPublicHostCode();
        if (code == null) {
            setPublicToggleState(false, false);
            return;
        }
        mPublicRoomToggle.setEnabled(false);
        String title = mActivity.getString(R.string.battlyworlds_public_room_fallback, getPlayerName());
        PojavApplication.sExecutorService.execute(() -> {
            try {
                BattlyWorldsInvites.setRoomPublic(mActivity, code, makePublic, title);
                if (makePublic) {
                    BattlyWorldsInvites.startPublicRoomHeartbeat(mActivity, code);
                } else {
                    BattlyWorldsInvites.stopPublicRoomHeartbeat();
                }
                Tools.MAIN_HANDLER.post(() -> {
                    mRoomPublic = makePublic;
                    setPublicToggleState(makePublic, true);
                    Toast.makeText(mActivity, makePublic
                            ? R.string.battlyworlds_public_enabled
                            : R.string.battlyworlds_private_enabled, Toast.LENGTH_SHORT).show();
                });
            } catch (Throwable throwable) {
                Tools.MAIN_HANDLER.post(() -> {
                    setPublicToggleState(mRoomPublic, true);
                    Tools.showError(mActivity, throwable);
                });
            }
        });
    }

    private void setPublicToggleState(boolean isPublic, boolean enabled) {
        mUpdatingVisibility = true;
        mRoomPublic = isPublic;
        mPublicRoomToggle.setChecked(isPublic);
        mPublicRoomToggle.setText(isPublic
                ? R.string.battlyworlds_room_public_short
                : R.string.battlyworlds_room_private_short);
        mPublicRoomToggle.setEnabled(enabled);
        mUpdatingVisibility = false;
    }

    private String simpleStateTitle(String hostCode, String guestUrl) {
        if (hostCode != null) return mActivity.getString(R.string.battlyworlds_ready_to_invite);
        if (guestUrl != null) return mActivity.getString(R.string.battlyworlds_connected);
        return mActivity.getString(R.string.battlyworlds_ready);
    }

    private void copyCurrentResult() {
        String value = getPublicHostCode();
        if (value == null) value = BattlyWorldsManager.getGuestUrl(mCurrentState);
        if (value == null || value.trim().isEmpty()) {
            Toast.makeText(mActivity, R.string.battlyworlds_nothing_to_copy, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("BattlyWorlds", value));
            Toast.makeText(mActivity, R.string.battlyworlds_copied, Toast.LENGTH_SHORT).show();
        }
    }

    private void showLogs() {
        BattlyWorldsPanel dialog = new BattlyWorldsPanel(mActivity, R.string.battlyworlds_logs,
                R.drawable.ic_battly_logs_line, 660);
        EditText search = dialog.field(R.string.battlyworlds_logs_search_hint, R.drawable.bui_search);
        dialog.body.addView(search, dialog.full(4));
        SwitchCompat live = dialog.toggle(R.string.battlyworlds_logs_live);
        dialog.body.addView(live, dialog.full(2));
        TextView textView = dialog.text(0, 12, TEXT_MUTED);
        textView.setTextIsSelectable(true);
        textView.setTypeface(Typeface.MONOSPACE);
        textView.setBackground(LauncherUi.shape(mActivity, BattlyWorldsPanel.SURFACE, 0, 6));
        textView.setPadding(dp(10), dp(10), dp(10), dp(10));
        dialog.body.addView(textView, dialog.full(4));

        final String[] raw = {BattlyWorldsManager.collectLogs()};
        Runnable refresh = () -> textView.setText(filterLogs(simplifyLogs(raw[0]), search.getText().toString()));
        refresh.run();
        search.addTextChangedListener(new SimpleTextWatcher(refresh));

        final boolean[] running = {false};
        Runnable ticker = new Runnable() {
            @Override
            public void run() {
                if (!running[0]) return;
                raw[0] = BattlyWorldsManager.collectLogs();
                refresh.run();
                Tools.MAIN_HANDLER.postDelayed(this, 1000);
            }
        };
        live.setOnCheckedChangeListener((buttonView, isChecked) -> {
            running[0] = isChecked;
            Tools.MAIN_HANDLER.removeCallbacks(ticker);
            if (isChecked) Tools.MAIN_HANDLER.post(ticker);
        });

        dialog.footerAction(R.string.global_save, R.drawable.bui_download, false, () -> saveLogs(raw[0]));
        dialog.footerAction(R.string.global_copy, R.drawable.ic_battly_copy_line, true, () -> copyText(raw[0]));
        dialog.setOnDismissListener(d -> {
            running[0] = false;
            Tools.MAIN_HANDLER.removeCallbacks(ticker);
        });
        dialog.show();
    }

    private String filterLogs(String logs, String query) {
        String cleanQuery = query == null ? "" : query.trim().toLowerCase();
        if (cleanQuery.isEmpty()) return logs;
        StringBuilder builder = new StringBuilder();
        for (String line : logs.split("\n")) {
            if (line.toLowerCase().contains(cleanQuery)) builder.append(line).append('\n');
        }
        return builder.toString();
    }

    private void shareCurrentInvite() {
        String code = getPublicHostCode();
        if (!mHostRealCode.equals(BattlyWorldsManager.getHostCode(mCurrentState))
                || !BattlyWorldsInvites.looksLikeShortCode(code)) {
            Toast.makeText(mActivity, R.string.battlyworlds_invite_no_room, Toast.LENGTH_SHORT).show();
            return;
        }
        mSharePanel = BattlyWorldsInviteShare.show(mActivity, code.trim());
        mSharePanel.setOnDismissListener(d -> mSharePanel = null);
    }

    private String simplifyLogs(String logs) {
        if (logs == null || logs.trim().isEmpty()) {
            return mActivity.getString(R.string.battlyworlds_logs_empty);
        }
        StringBuilder builder = new StringBuilder();
        for (String rawLine : logs.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            if (line.contains("Welcome using Terracotta")
                    || line.contains("profiles:")
                    || line.contains("machine_id")
                    || line.contains("Local IP Addresses")
                    || line.contains("AppState has been locked")) {
                continue;
            }
            line = line.replace("[State]: Switch to AppState::", "Estado: ");
            line = line.replace("[Core]: Setting to state ", "Nucleo: ");
            line = line.replace("[Server Scanner]:", "Escaner:");
            line = line.replace("[RoomExperiment]:", "Sala:");
            line = line.replace("[ScaffoldingClient]:", "Conexion:");
            line = line.replace("[Android]:", "Android:");
            builder.append(line).append('\n');
        }
        String result = builder.toString().trim();
        return result.isEmpty() ? mActivity.getString(R.string.battlyworlds_logs_empty) : result;
    }

    private void saveLogs(String logs) {
        try {
            File file = new File(Tools.DIR_GAME_HOME, "battlyworlds-log.txt");
            Tools.write(file.getAbsolutePath(), logs);
            Toast.makeText(mActivity, mActivity.getString(R.string.battlyworlds_logs_saved, file.getName()), Toast.LENGTH_SHORT).show();
        } catch (Throwable throwable) {
            Tools.showError(mActivity, throwable);
        }
    }

    private void copyText(String text) {
        ClipboardManager clipboard = (ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("BattlyWorlds logs", text));
            Toast.makeText(mActivity, R.string.battlyworlds_copied, Toast.LENGTH_SHORT).show();
        }
    }

    private String getPlayerName() {
        MinecraftAccount account = PojavProfile.getCurrentProfileContent(mActivity, null);
        if (account != null && account.username != null && !account.username.trim().isEmpty()) {
            return account.username.replace("Demo.", "");
        }
        return mActivity.getString(R.string.battlyworlds_player_anonymous);
    }


    private void setBusy(boolean busy) {
        mBusy = busy;
        if (busy) {
            mStatus.setText(R.string.battlyworlds_state_loading_nodes);
            setHostEnabled(false);
        } else {
            refreshState();
        }
    }


    private void setHostEnabled(boolean enabled) {
        mHostButton.setEnabled(enabled);
        mHostButton.setAlpha(enabled ? 1f : 0.45f);
    }

    private void centerDialogWindow(Window window) {
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.gravity = Gravity.CENTER;
        attributes.x = 0;
        attributes.y = 0;
        if (PREF_IGNORE_NOTCH && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            attributes.layoutInDisplayCutoutMode = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        window.setAttributes(attributes);
        window.setGravity(Gravity.CENTER);
    }

    private void sortFriends(List<BattlyWorldsInvites.Friend> friends) {
        if (friends == null) return;
        Collections.sort(friends, Comparator
                .comparing((BattlyWorldsInvites.Friend f) -> !isOnline(f))
                .thenComparing(f -> f.username.toLowerCase()));
    }

    private List<BattlyWorldsInvites.Friend> filterFriends(List<BattlyWorldsInvites.Friend> friends, String query) {
        String clean = query == null ? "" : query.trim().toLowerCase();
        List<BattlyWorldsInvites.Friend> result = new ArrayList<>();
        if (friends == null) return result;
        for (BattlyWorldsInvites.Friend friend : friends) {
            if (clean.isEmpty() || friend.username.toLowerCase().contains(clean)) result.add(friend);
        }
        return result;
    }

    private boolean isOnline(BattlyWorldsInvites.Friend friend) {
        if (friend == null || friend.state == null) return false;
        String state = friend.state.trim().toLowerCase();
        return !state.isEmpty()
                && !"offline".equals(state)
                && !"desconectado".equals(state)
                && !"0".equals(state)
                && !"false".equals(state);
    }


    private int dp(int value) {
        return (int) (value * mActivity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static class SimpleTextWatcher implements TextWatcher {
        private final Runnable mRunnable;

        SimpleTextWatcher(Runnable runnable) {
            mRunnable = runnable;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            mRunnable.run();
        }

        @Override
        public void afterTextChanged(Editable s) {
        }
    }
}
