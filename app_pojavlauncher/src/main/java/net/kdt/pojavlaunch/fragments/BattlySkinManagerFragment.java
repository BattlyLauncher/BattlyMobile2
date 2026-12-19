package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyCapeApi;
import net.kdt.pojavlaunch.utils.BattlySkinApi;
import net.kdt.pojavlaunch.utils.BattlySkinPreviewRenderer;
import net.kdt.pojavlaunch.utils.HomeSkinLoader;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.OfflineSkinManager;
import net.kdt.pojavlaunch.utils.SkinMarketplace;
import net.kdt.pojavlaunch.value.MinecraftAccount;

public class BattlySkinManagerFragment extends Fragment {
    public static final String TAG = "BattlySkinManagerFragment";

    private final ActivityResultLauncher<String[]> mSkinPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::onSkinPicked);
    private final ActivityResultLauncher<String[]> mCapePicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::onCapePicked);
    private WardrobePreview preview;
    private WardrobeMarket market;
    private Button marketTab;
    private View actions;
    private String username;
    private boolean canApplyMarket;
    private ScrollView scroll;
    private GridLayout skins, capes;
    private Button skinsTab, capesTab, option, upload, apply;
    private View delete, refresh, progress;
    private TextView status, help;
    private AlertDialog confirmation;
    private boolean capeMode, local, loading;
    private int mRequestId;
    private BattlySkinApi.SkinLibrary library;
    private BattlyCapeApi.CapeLibrary capeLibrary;
    private String capeError;
    // Entries describe what is being tried on; their selected flags belong to the server.
    private BattlySkinApi.SkinEntry skin;
    private BattlyCapeApi.CapeEntry cape;
    private String skinTexture, capeTexture;

    public BattlySkinManagerFragment() {
        super(R.layout.fragment_bui_wardrobe);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        preview = view.findViewById(R.id.wardrobe_preview);
        scroll = view.findViewById(R.id.wardrobe_scroll);
        skins = view.findViewById(R.id.wardrobe_skin_grid);
        capes = view.findViewById(R.id.wardrobe_cape_grid);
        market = new WardrobeMarket(this, view);
        marketTab = view.findViewById(R.id.wardrobe_market);
        actions = view.findViewById(R.id.wardrobe_actions);
        skinsTab = view.findViewById(R.id.wardrobe_skins);
        capesTab = view.findViewById(R.id.wardrobe_capes);
        status = view.findViewById(R.id.wardrobe_status);
        help = view.findViewById(R.id.wardrobe_help);
        option = view.findViewById(R.id.wardrobe_option);
        refresh = view.findViewById(R.id.wardrobe_refresh);
        progress = view.findViewById(R.id.wardrobe_loading);
        upload = view.findViewById(R.id.wardrobe_upload);
        apply = view.findViewById(R.id.wardrobe_apply);
        delete = view.findViewById(R.id.wardrobe_delete);

        LauncherMotion.press(refresh);
        LauncherMotion.press(delete);
        refresh.setOnClickListener(v -> {
            if (market.visible()) market.refresh();
            else refreshLibrary();
        });
        marketTab.setOnClickListener(v -> {
            if (loading || market.visible()) return;
            capeMode = false;
            preview.turn(false);
            market.open();
            bindControls();
        });
        skinsTab.setOnClickListener(v -> switchTab(false));
        capesTab.setOnClickListener(v -> switchTab(true));
        upload.setOnClickListener(v -> {
            if (capeMode && (capeLibrary == null || !capeLibrary.premium)) {
                toast(getString(R.string.battly_capes_plus_required));
                return;
            }
            (capeMode ? mCapePicker : mSkinPicker).launch(new String[]{"image/png"});
        });
        Context app = requireContext().getApplicationContext();
        option.setOnClickListener(v -> {
            if (capeMode) runMutation(() -> BattlyCapeApi.clearCape(app), R.string.battly_capes_disabled);
            else runMutation(() -> BattlySkinApi.toggleSlim(app), R.string.battly_skins_slim_done);
        });
        apply.setOnClickListener(v -> applySelection(app));
        delete.setOnClickListener(v -> confirmDelete(app));
        refreshLibrary();
    }

    @Override
    public void onDestroyView() {
        mRequestId++;
        if (confirmation != null) confirmation.dismiss();
        confirmation = null;
        market.close();
        market = null;
        marketTab = null;
        actions = null;
        preview.release();
        preview = null;
        skins = capes = null;
        scroll = null;
        skinsTab = capesTab = option = upload = apply = null;
        status = help = null;
        delete = refresh = progress = null;
        skinTexture = capeTexture = null;
        super.onDestroyView();
    }

    private boolean current(int request) {
        return request == mRequestId && preview != null && isAdded();
    }

    private void switchTab(boolean showCapes) {
        if (loading || (!market.visible() && capeMode == showCapes)) return;
        capeMode = showCapes;
        if (market.visible()) {
            market.close();
            restorePreview();
        } else preview.turn(capeMode);
        scroll.scrollTo(0, 0);
        bindControls();
        LauncherMotion.section(scroll);
    }

    void restorePreview() {
        String model = local && skinTexture == null
                ? HomeSkinLoader.placeholderDataUri(requireContext()) : skinTexture;
        preview.show(model, capeTexture, library != null ? Boolean.valueOf(library.slim) : null, capeMode);
    }

    void previewMarketSkin(String data, boolean slim) {
        preview.show(data, capeTexture, slim, false);
    }

    void marketProgress(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        refresh.setVisibility(busy ? View.INVISIBLE : View.VISIBLE);
    }

    void applyCommunity(SkinMarketplace.Skin selected) {
        if (loading) return;
        if (!canApplyMarket || (!local && library == null)) {
            toast(getString(R.string.battly_skins_auth_required));
            return;
        }
        Context app = requireContext().getApplicationContext();
        BattlySkinApi.SkinLibrary snapshot = library;
        String name = username;
        market.close();
        restorePreview();
        runMutation(() -> BattlySkinApi.applyCommunity(app, name, snapshot, selected),
                local ? R.string.battly_skins_offline_saved : R.string.battly_skins_applied_offline);
    }

    private void bindControls() {
        boolean browsing = market.visible();
        marketTab.setSelected(browsing);
        marketTab.setEnabled(!loading);
        marketTab.setAlpha(loading ? .5f : 1f);
        styleTab(marketTab, browsing, R.drawable.bui_globe);
        actions.setVisibility(browsing ? View.GONE : View.VISIBLE);
        scroll.setVisibility(browsing ? View.GONE : View.VISIBLE);
        boolean hasChoice = capeMode ? cape != null : skin != null;
        boolean active = hasChoice && (capeMode ? cape.selected : skin.selected);
        boolean available = capeMode ? capeLibrary != null : library != null;
        skinsTab.setSelected(!capeMode && !browsing);
        capesTab.setSelected(capeMode);
        capesTab.setVisibility(local ? View.GONE : View.VISIBLE);
        styleTab(skinsTab, !capeMode && !browsing, R.drawable.bui_shirt);
        styleTab(capesTab, capeMode, R.drawable.ic_plus_cape);
        if (browsing) {
            option.setVisibility(View.GONE);
            return;
        }
        skins.setVisibility(capeMode ? View.GONE : View.VISIBLE);
        capes.setVisibility(capeMode ? View.VISIBLE : View.GONE);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        refresh.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);

        option.setVisibility(available ? View.VISIBLE : View.GONE);
        option.setEnabled(!loading);
        if (capeMode) {
            option.setText(R.string.battly_capes_disable);
            option.setContentDescription(null);
            icon(option, R.drawable.ic_close_white, LauncherUi.MINT);
        } else if (library != null) {
            option.setText(library.slim ? R.string.battly_skins_model_slim : R.string.battly_skins_model_classic);
            option.setContentDescription(getString(R.string.battly_skins_slim) + ", " + option.getText());
            icon(option, R.drawable.bui_chevrons_up_down, LauncherUi.MINT);
        }
        upload.setText(!capeMode ? R.string.battly_skins_upload : capeLibrary != null && !capeLibrary.premium
                ? R.string.battly_capes_upload_plus : R.string.battly_capes_upload);
        upload.setEnabled(!loading && (!capeMode || available));
        boolean primaryUpload = !hasChoice || active;
        upload.setBackgroundResource(primaryUpload ? R.drawable.bui_play : R.drawable.bg_battly_popup);
        int color = primaryUpload ? 0xff0b2021 : LauncherUi.MINT;
        upload.setTextColor(color);
        icon(upload, R.drawable.bui_cloud_upload, color);
        apply.setVisibility(hasChoice ? View.VISIBLE : View.GONE);
        apply.setEnabled(!active && !loading);
        apply.setText(!active ? R.string.battly_skins_apply : capeMode
                ? R.string.battly_capes_active : R.string.battly_skins_active_label);
        apply.setBackgroundResource(active ? R.drawable.bg_battly_popup : R.drawable.bui_play);
        apply.setTextColor(active ? LauncherUi.MINT : 0xff0b2021);
        icon(apply, R.drawable.bui_check, apply.getCurrentTextColor());
        delete.setVisibility(hasChoice && (!capeMode || cape.deletable) ? View.VISIBLE : View.GONE);
        delete.setEnabled(!loading);

        GridLayout grid = capeMode ? capes : skins;
        Object choice = capeMode ? cape : skin;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View item = grid.getChildAt(i);
            if (item.getTag() == null) continue;
            boolean selected = choice == item.getTag();
            item.setEnabled(!loading);
            if (item.isSelected() == selected && item.getBackground() != null) continue;
            item.setSelected(selected);
            item.setBackground(LauncherUi.shape(requireContext(), selected ? 0xff203d3a : 0xff10191f,
                    selected ? LauncherUi.MINT : 0x29ffffff, 8));
        }
        bindLabels(active);
    }

    private void styleTab(Button tab, boolean selected, int drawable) {
        tab.setBackground(LauncherUi.shape(requireContext(), selected ? 0xff203d3a : 0, 0, 6));
        tab.setTextColor(selected ? LauncherUi.MINT : LauncherUi.MUTED);
        icon(tab, drawable, tab.getCurrentTextColor());
    }

    private void icon(Button button, int drawable, int color) {
        boolean compact = local || getResources().getConfiguration().screenWidthDp < 760;
        button.setCompoundDrawablesRelative(compact ? null : LauncherUi.icon(requireContext(), drawable, 17, color),
                null, null, null);
    }

    private void bindLabels(boolean active) {
        help.setText(null);
        if (loading && library == null) {
            status.setText(capeMode ? R.string.battly_capes_loading : R.string.battly_skins_loading);
        } else if (local) {
            status.setText(skinTexture == null ? R.string.battly_skins_no_selected : R.string.battly_skins_current);
            help.setText(R.string.skin_market_local);
        } else if (library == null) {
            status.setText(R.string.battly_skins_auth_required);
        } else if (capeMode && capeLibrary == null) {
            status.setText(R.string.battly_capes_unavailable);
            if (Tools.isValidString(capeError) && !capeError.contains("HTTP 404")) help.setText(capeError);
        } else if (capeMode) {
            status.setText(cape == null ? R.string.battly_capes_none : active
                    ? R.string.battly_capes_active : R.string.battly_capes_previewing);
            help.setText(capeLibrary.capes.isEmpty() ? R.string.battly_capes_empty : R.string.battly_capes_description);
        } else {
            status.setText(skin == null ? R.string.battly_skins_no_selected : active
                    ? R.string.battly_skins_current : R.string.battly_skins_previewing_clean);
            help.setText(library.skins.isEmpty() ? R.string.battly_skins_empty : R.string.battly_skins_upload_desc);
        }
        help.setVisibility(help.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void applySelection(Context app) {
        if (capeMode) {
            String id = cape.id;
            runMutation(() -> BattlyCapeApi.setCape(app, id), R.string.battly_capes_applied);
        } else {
            String username = library.username;
            String id = skin.id;
            boolean slim = library.slim;
            runMutation(() -> {
                BattlySkinApi.setSkin(app, id);
                OfflineSkinManager.saveSkin(app, username, BattlySkinApi.downloadSkinBytes(username, id), slim);
            }, R.string.battly_skins_applied_offline);
        }
    }

    private void confirmDelete(Context app) {
        boolean deletingCape = capeMode;
        String id = deletingCape ? cape.id : skin.id;
        String name = deletingCape ? capeName(cape) : skinName(library.skins.indexOf(skin));
        confirmation = Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.battly_files_delete_title)
                .setMessage(getString(R.string.battly_files_delete_message, name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.global_delete, (dialog, which) -> {
                    if (deletingCape) runMutation(() -> BattlyCapeApi.deleteCape(app, id), R.string.battly_capes_deleted);
                    else runMutation(() -> BattlySkinApi.deleteSkin(app, id), R.string.battly_skins_deleted);
                }));
    }

    private void onSkinPicked(Uri uri) {
        if (uri == null) {
            return;
        }
        Context appContext = requireContext().getApplicationContext();
        int request = mRequestId;
        setLoading(true);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                MinecraftAccount currentAccount = PojavProfile.serviceProfile(appContext);
                String offlineUsername = currentAccount == null ? "Steve" : currentAccount.username;
                byte[] skinBytes = BattlySkinApi.readSkinBytesForOffline(appContext, uri);
                OfflineSkinManager.saveSkin(appContext, offlineUsername, skinBytes);
                if (currentAccount == null || currentAccount.isLocal()) {
                    Tools.runOnUiThread(() -> {
                        if (!current(request)) return;
                        toast(getString(R.string.battly_skins_offline_saved));
                        skinTexture = "data:image/png;base64," + android.util.Base64.encodeToString(skinBytes, android.util.Base64.NO_WRAP);
                        preview.show(skinTexture, null, null, false);
                        setLoading(false);
                    });
                    return;
                }
                BattlySkinApi.UploadResult result = BattlySkinApi.uploadSkin(appContext, uri);
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    toast(getString(R.string.battly_skins_uploaded_offline, result.skinId));
                    refreshLibrary();
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    showError(e);
                });
            }
        });
    }

    private void onCapePicked(Uri uri) {
        if (uri == null) return;
        Context appContext = requireContext().getApplicationContext();
        int request = mRequestId;
        setLoading(true);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                BattlyCapeApi.UploadResult result = BattlyCapeApi.uploadCape(appContext, uri);
                BattlyCapeApi.setCape(appContext, result.capeId);
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    toast(getString(R.string.battly_capes_uploaded));
                    refreshLibrary();
                });
            } catch (Exception exception) {
                Tools.runOnUiThread(() -> {
                    if (current(request)) showError(exception);
                });
            }
        });
    }

    private void refreshLibrary() {
        if (!isAdded() || preview == null) return;
        int request = ++mRequestId;
        Context app = requireContext().getApplicationContext();
        MinecraftAccount account = PojavProfile.serviceProfile(app);
        local = account != null && account.isLocal();
        if (local) capeMode = false;
        username = account == null ? null : account.username;
        canApplyMarket = account != null && (local || account.isBattly());
        if (market.visible()) market.close();
        skinsTab.setText(local ? username : getString(R.string.skin_tab));
        status.setTextColor(local ? LauncherUi.MINT : 0xffc4cfd5);
        status.setTextSize(local ? 15 : 12);
        help.setTextSize(local ? 14 : 12);
        library = null;
        capeLibrary = null;
        skin = null;
        cape = null;
        skinTexture = capeTexture = null;
        skins.removeAllViews();
        capes.removeAllViews();
        scroll.scrollTo(0, 0);
        setLoading(true);
        if (local) {
            String username = account.username;
            PojavApplication.sExecutorService.execute(() -> {
                String data = readLocalSkinDataUri(OfflineSkinManager.getSkinFile(username));
                String model = data != null ? data : HomeSkinLoader.placeholderDataUri(app);
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    skinTexture = data;
                    preview.show(model, null, data == null ? Boolean.FALSE : null, false);
                    setLoading(false);
                });
            });
            return;
        }
        PojavApplication.sExecutorService.execute(() -> {
            try {
                BattlySkinApi.SkinLibrary loaded = BattlySkinApi.loadLibrary(app);
                HomeSkinLoader.onLibraryLoaded(app, loaded);
                CapeLoadResult result = loadCapeLibrarySafely(app);
                String currentSkin = safeLoadCurrentSkin(loaded.username);
                String currentCape = result.library == null ? null : safeLoadCurrentCape(result.library);
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    library = loaded;
                    capeLibrary = result.library;
                    capeError = result.error;
                    skinTexture = currentSkin;
                    capeTexture = currentCape;
                    fillGallery();
                    preview.show(skinTexture, capeTexture, library.slim, capeMode);
                    setLoading(false);
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    preview.fallback(null);
                    showError(e);
                });
            }
        });
    }

    private void fillGallery() {
        int width = getResources().getConfiguration().screenWidthDp;
        int galleryWidth = Math.round((width - 54) * .64f);
        int columns = Math.max(2, Math.min(7, galleryWidth / 100));
        skins.setColumnCount(columns);
        capes.setColumnCount(columns);
        String username = library.username;
        for (int i = 0; i < library.skins.size(); i++) {
            BattlySkinApi.SkinEntry entry = library.skins.get(i);
            if (entry.selected) skin = entry;
            addTile(skins, entry, entry.selected, skinName(i), () -> {
                Bitmap bitmap = BattlySkinApi.downloadSkinBitmap(username, entry.id);
                if (bitmap.getWidth() > 64) {
                    bitmap = Bitmap.createScaledBitmap(bitmap, 64, bitmap.getHeight() == bitmap.getWidth() ? 64 : 32, false);
                }
                return BattlySkinPreviewRenderer.renderCardPreview(bitmap);
            }, v -> tryOn(username, entry, null));
        }
        if (capeLibrary != null) {
            for (BattlyCapeApi.CapeEntry entry : capeLibrary.capes) {
                if (entry.selected) cape = entry;
                addTile(capes, entry, entry.selected, capeName(entry),
                        () -> BattlyCapeApi.downloadCapeBitmap(entry.url), v -> tryOn(username, null, entry));
            }
        }
        // Keep a short first row the same width per tile as a full collection.
        for (GridLayout grid : new GridLayout[]{skins, capes}) {
            if (grid.getChildCount() == 0) continue;
            while (grid.getChildCount() < columns) grid.addView(new Space(requireContext()), tileParams());
        }
    }

    private GridLayout.LayoutParams tileParams() {
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.width = 0;
        params.height = dp(118);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        return params;
    }

    private void addTile(GridLayout grid, Object entry, boolean equipped, String label,
                         Thumbnail source, View.OnClickListener click) {
        Context context = requireContext();
        FrameLayout tile = new FrameLayout(context);
        tile.setTag(entry);
        tile.setFocusable(true);
        tile.setOnClickListener(click);
        LauncherMotion.press(tile);
        CharSequence description = label;
        if (equipped) description = label + ", " + getString(grid == skins
                ? R.string.battly_skins_active_label : R.string.battly_capes_active);
        tile.setContentDescription(description);
        grid.addView(tile, tileParams());

        ImageView picture = new ImageView(context);
        picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        picture.setImageDrawable(LauncherUi.icon(context, grid == skins
                ? R.drawable.bui_shirt : R.drawable.ic_plus_cape, 22, LauncherUi.MUTED));
        picture.setPadding(dp(6), dp(7), dp(6), dp(25));
        tile.addView(picture, -1, -1);

        TextView caption = LauncherUi.label(context, label, 11, equipped ? LauncherUi.MINT : LauncherUi.MUTED);
        caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        caption.setPadding(dp(6), 0, dp(6), dp(3));
        caption.setGravity(Gravity.CENTER);
        tile.addView(caption, new FrameLayout.LayoutParams(-1, dp(25), Gravity.BOTTOM));
        if (equipped) {
            ImageView tick = new ImageView(context);
            tick.setImageDrawable(LauncherUi.icon(context, R.drawable.bui_check, 14, 0xff0b2021));
            tick.setBackground(LauncherUi.shape(context, LauncherUi.MINT, 0, 6));
            tick.setPadding(dp(3), dp(3), dp(3), dp(3));
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END);
            params.topMargin = dp(5);
            params.setMarginEnd(dp(5));
            tile.addView(tick, params);
        }
        int request = mRequestId;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                Bitmap bitmap = source.load();
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    BitmapDrawable texture = new BitmapDrawable(getResources(), bitmap);
                    texture.setFilterBitmap(false);
                    picture.setImageDrawable(texture);
                });
            } catch (Exception ignored) {
                // Leave the item icon available for retry via the full preview.
            }
        });
    }

    private String skinName(int index) {
        return getString(R.string.battly_skins_item_label) + " " + (index + 1);
    }

    private String capeName(BattlyCapeApi.CapeEntry entry) {
        return Tools.isValidString(entry.name) ? entry.name : readableCapeName(entry.id);
    }

    private void tryOn(String username, BattlySkinApi.SkinEntry nextSkin, BattlyCapeApi.CapeEntry nextCape) {
        if (loading) return;
        if ((nextSkin != null && nextSkin == skin && skinTexture != null)
                || (nextCape != null && nextCape == cape && capeTexture != null)) {
            preview.turn(capeMode);
            return;
        }
        int request = mRequestId;
        setLoading(true);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                String data = nextSkin != null ? BattlySkinApi.downloadSkinDataUri(username, nextSkin.id)
                        : BattlyCapeApi.downloadCapeDataUri(nextCape.url);
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    if (nextSkin != null) {
                        skin = nextSkin;
                        skinTexture = data;
                    } else {
                        cape = nextCape;
                        capeTexture = data;
                    }
                    preview.show(skinTexture, capeTexture, library.slim, capeMode);
                    setLoading(false);
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (current(request)) showError(e);
                });
            }
        });
    }

    private interface Thumbnail {
        Bitmap load() throws Exception;
    }

    private void setLoading(boolean busy) {
        loading = busy;
        bindControls();
    }

    private String readLocalSkinDataUri(java.io.File skinFile) {
        try (java.io.FileInputStream inputStream = new java.io.FileInputStream(skinFile);
             java.io.ByteArrayOutputStream outputStream = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inputStream.read(buffer)) >= 0) {
                outputStream.write(buffer, 0, read);
            }
            return "data:image/png;base64," + android.util.Base64.encodeToString(outputStream.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String safeLoadCurrentSkin(String username) {
        try {
            return BattlySkinApi.downloadCurrentSkinDataUri(username);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String safeLoadCurrentCape(BattlyCapeApi.CapeLibrary library) {
        if (!Tools.isValidString(library.establishedCapeId)) return null;
        for (BattlyCapeApi.CapeEntry entry : library.capes) {
            if (entry.selected) {
                try {
                    return BattlyCapeApi.downloadCapeDataUri(entry.url);
                } catch (Exception ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private CapeLoadResult loadCapeLibrarySafely(Context context) {
        try {
            return new CapeLoadResult(BattlyCapeApi.loadLibrary(context), null);
        } catch (Exception exception) {
            String message = Tools.isValidString(exception.getMessage())
                    ? exception.getMessage() : null;
            return new CapeLoadResult(null, message);
        }
    }

    private String readableCapeName(String id) {
        if (!Tools.isValidString(id)) return getString(R.string.battly_capes_custom);
        if (id.endsWith("_custom")) return getString(R.string.battly_capes_custom);
        String normalized = id.replace('-', ' ').replace('_', ' ').trim();
        if (normalized.isEmpty()) return getString(R.string.battly_capes_official);
        return Character.toUpperCase(normalized.charAt(0)) + normalized.substring(1);
    }

    private void runMutation(Mutation mutation, int successTextRes) {
        int request = mRequestId;
        setLoading(true);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                mutation.run();
                Tools.runOnUiThread(() -> {
                    if (!current(request)) return;
                    toast(getString(successTextRes));
                    refreshLibrary();
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (current(request)) showError(e);
                });
            }
        });
    }

    private void showError(Exception e) {
        setLoading(false);
        toast(getString(R.string.battly_skins_error, e.getMessage()));
    }

    private void toast(String message) {
        if (isAdded()) {
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int value) {
        return LauncherUi.dp(requireContext(), value);
    }

    private interface Mutation {
        void run() throws Exception;
    }

    private static final class CapeLoadResult {
        final BattlyCapeApi.CapeLibrary library;
        final String error;

        CapeLoadResult(BattlyCapeApi.CapeLibrary library, String error) {
            this.library = library;
            this.error = error;
        }
    }
}
