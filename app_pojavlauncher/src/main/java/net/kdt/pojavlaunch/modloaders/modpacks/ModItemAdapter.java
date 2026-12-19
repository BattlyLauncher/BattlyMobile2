package net.kdt.pojavlaunch.modloaders.modpacks;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.util.Log;
import android.view.ViewGroup;
import android.view.ViewStub;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy;
import com.bumptech.glide.request.target.BitmapImageViewTarget;
import com.google.android.gms.ads.nativead.NativeAd;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyNativeAdHelper;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModpackApi;
import net.kdt.pojavlaunch.modloaders.modpacks.api.DependencyPlan;
import net.kdt.pojavlaunch.modloaders.modpacks.imagecache.ImageReceiver;
import net.kdt.pojavlaunch.modloaders.modpacks.imagecache.ModIconCache;
import net.kdt.pojavlaunch.modloaders.modpacks.models.Constants;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModDetail;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModDependency;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModItem;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchResult;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.TaskCountListener;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.lang.ref.WeakReference;
import java.util.concurrent.Future;

public class ModItemAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> implements TaskCountListener {
    private static final ModItem[] MOD_ITEMS_EMPTY = new ModItem[0];
    private static final int VIEW_TYPE_MOD_ITEM = 0;
    private static final int VIEW_TYPE_LOADING = 1;
    private static final int VIEW_TYPE_NATIVE_AD = 2;

    private interface ChoiceListener {
        void onChoice(int position);
    }

    /* This my seem horribly inefficient but it is in fact the most efficient way without effectively writing a weak collection from scratch */
    private final Set<ViewHolder> mViewHolderSet = Collections.newSetFromMap(new WeakHashMap<>());
    private final ModIconCache mIconCache = new ModIconCache();
    private final SearchResultCallback mSearchResultCallback;
    private ModItem[] mModItems;
    private final ModpackApi mModpackApi;

    private Future<?> mTaskInProgress;
    private SearchFilters mSearchFilters;
    private SearchResult mCurrentResult;
    private boolean mLastPage;
    private boolean mTasksRunning;
    private final List<NativeAd> mNativeAds = new ArrayList<>();
    private List<Integer> mAdPositions = Collections.emptyList();
    private long mAdSeed;
    private int mAdGeneration;
    private WeakReference<Activity> mAdActivity = new WeakReference<>(null);
    private String mAdUnitId;
    private int mLoadedPageCount;
    private int mRequestedAdBatches;
    private WeakReference<RecyclerView> mRecyclerView = new WeakReference<>(null);
    private volatile boolean mReleased;


    public ModItemAdapter(Resources resources, ModpackApi api, SearchResultCallback callback) {
        mModpackApi = api;
        mModItems = new ModItem[]{};
        mSearchResultCallback = callback;
    }

    public void performSearchQuery(SearchFilters searchFilters) {
        Tools.runOnUiThread(() -> runWhenRecyclerIdle(() -> {
            if (mReleased) return;
            if(mTaskInProgress != null) {
                mTaskInProgress.cancel(true);
                mTaskInProgress = null;
            }
            this.mSearchFilters = searchFilters;
            clearNativeAds();
            mLoadedPageCount = 0;
            mRequestedAdBatches = 0;
            mAdSeed = (searchFilters.name == null ? 0 : searchFilters.name.hashCode())
                    * 31L + searchFilters.contentType;
            this.mLastPage = false;
            notifyDataSetChanged();
            mTaskInProgress = new SelfReferencingFuture(new SearchApiTask(mSearchFilters, null))
                    .startOnExecutor(PojavApplication.sExecutorService);
        }));
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);
        mRecyclerView = new WeakReference<>(recyclerView);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        if (mRecyclerView.get() == recyclerView) {
            clearBindings();
            mRecyclerView.clear();
        }
        super.onDetachedFromRecyclerView(recyclerView);
    }

    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
        if (holder instanceof ViewHolder) ((ViewHolder) holder).clearBinding();
        super.onViewRecycled(holder);
    }

    private void clearBindings() {
        for (ViewHolder holder : mViewHolderSet) holder.clearBinding();
    }

    private void runWhenRecyclerIdle(Runnable action) {
        RecyclerView recyclerView = mRecyclerView.get();
        if (recyclerView != null && recyclerView.isComputingLayout()) {
            recyclerView.post(() -> runWhenRecyclerIdle(action));
            return;
        }
        action.run();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup viewGroup, int viewType) {
        LayoutInflater layoutInflater = LayoutInflater.from(viewGroup.getContext());
        View view;
        switch (viewType) {
            case VIEW_TYPE_MOD_ITEM:
                // Create a new view, which defines the UI of the list item
                view = layoutInflater.inflate(R.layout.view_mod, viewGroup, false);
                return new ViewHolder(view);
            case VIEW_TYPE_LOADING:
                // Create a new view, which is actually just the progress bar
                view = layoutInflater.inflate(R.layout.view_loading, viewGroup, false);
                return new LoadingViewHolder(view);
            case VIEW_TYPE_NATIVE_AD:
                FrameLayout container = new FrameLayout(viewGroup.getContext());
                container.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                container.setPadding(0, 0, 0, Math.round(
                        8 * viewGroup.getResources().getDisplayMetrics().density));
                return new NativeAdViewHolder(container);
            default:
                throw new RuntimeException("Unimplemented view type!");
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        switch (getItemViewType(position)) {
            case VIEW_TYPE_MOD_ITEM:
                ((ModItemAdapter.ViewHolder)holder).setStateLimited(mModItems[toContentPosition(position)]);
                break;
            case VIEW_TYPE_LOADING:
                loadMoreResults();
                break;
            case VIEW_TYPE_NATIVE_AD:
                ((NativeAdViewHolder) holder).bind(mNativeAds.get(mAdPositions.indexOf(position)));
                break;
            default:
                throw new RuntimeException("Unimplemented view type!");
        }
    }

    @Override
    public int getItemCount() {
        int count = mModItems.length + mAdPositions.size();
        if(mLastPage || mModItems.length == 0) return count;
        return count + 1;
    }

    private void loadMoreResults() {
        if(mTaskInProgress != null) return;
        mTaskInProgress = new SelfReferencingFuture(new SearchApiTask(mSearchFilters, mCurrentResult))
                .startOnExecutor(PojavApplication.sExecutorService);
    }

    @Override
    public int getItemViewType(int position) {
        if (mAdPositions.contains(position)) return VIEW_TYPE_NATIVE_AD;
        if(position < mModItems.length + mAdPositions.size()) return VIEW_TYPE_MOD_ITEM;
        return VIEW_TYPE_LOADING;
    }

    public boolean isFullSpanPosition(int position) {
        return getItemViewType(position) == VIEW_TYPE_LOADING;
    }

    public void loadNativeAds(Activity activity, String unitId) {
        mAdActivity = new WeakReference<>(activity);
        mAdUnitId = unitId;
        requestAdsForLoadedPages();
    }

    private void requestAdsForLoadedPages() {
        Activity activity = mAdActivity.get();
        if (activity == null || mAdUnitId == null || mAdUnitId.isEmpty()) return;
        while (mRequestedAdBatches < mLoadedPageCount) {
            mRequestedAdBatches++;
            requestNativeAdBatch(activity, mAdUnitId, mAdGeneration);
        }
    }

    private void requestNativeAdBatch(Activity activity, String unitId, int generation) {
        Log.d("BattlyAds", "Requesting Workspace ad batch " + mRequestedAdBatches
                + " for " + mLoadedPageCount + " loaded page(s)");
        for (int i = 0; i < 2; i++) {
            BattlyNativeAdHelper.load(activity, unitId, new BattlyNativeAdHelper.Callback() {
                @Override
                public void onLoaded(NativeAd ad) {
                    Tools.runOnUiThread(() -> runWhenRecyclerIdle(() -> {
                        if (generation != mAdGeneration) {
                            ad.destroy();
                            return;
                        }
                        mNativeAds.add(ad);
                        Log.d("BattlyAds", "Workspace native ad inserted; total=" + mNativeAds.size());
                        rebuildAdPositions();
                        notifyDataSetChanged();
                    }));
                }

                @Override
                public void onFailed() {
                }
            });
        }
    }

    public void clearNativeAds() {
        mAdGeneration++;
        for (NativeAd ad : mNativeAds) ad.destroy();
        mNativeAds.clear();
        mAdPositions = Collections.emptyList();
    }

    public void release() {
        mReleased = true;
        clearBindings();
        if (mTaskInProgress != null) {
            mTaskInProgress.cancel(true);
            mTaskInProgress = null;
        }
        clearNativeAds();
        mAdActivity.clear();
        mRecyclerView.clear();
    }

    private void rebuildAdPositions() {
        mAdPositions = BattlyNativeAdHelper.randomAdPositions(
                mModItems.length, mNativeAds.size(), mAdSeed);
    }

    private int toContentPosition(int adapterPosition) {
        int offset = 0;
        for (int adPosition : mAdPositions) {
            if (adPosition < adapterPosition) offset++;
        }
        return adapterPosition - offset;
    }

    @Override
    public void onUpdateTaskCount(int taskCount) {
        Tools.runOnUiThread(()->{
            mTasksRunning = taskCount != 0;
            for(ViewHolder viewHolder : mViewHolderSet) {
                viewHolder.updateInstallButtonState();
            }
        });
    }

    private interface ProfileSelectionCallback {
        void onProfileSelected(MinecraftProfile profile);
    }

    /**
     * Basic viewholder with expension capabilities
     */
    public class ViewHolder extends RecyclerView.ViewHolder {

        private ModDetail mModDetail = null;
        private ModItem mModItem = null;
        private final TextView mTitle, mDescription, mMeta;
        private final ImageView mIconView, mSourceView;
        private WorkspaceInstallDialog mDetailsDialog;
        private WorkspaceInstallDialog mGalleryDialog;
        private final RequestManager mPreviewRequests;
        private TextView mExtendedLoaderSelector;
        private View mExtendedLoaderGroup, mExtendedMinecraftGroup;
        private TextView mExtendedLoaderBadge;
        private TextView mExtendedMinecraftSelector;
        private TextView mExtendedVersionSelector;
        private Button mExtendedButton;
        private Button mExtendedDependenciesButton;
        private TextView mExtendedErrorTextView;
        private TextView mExtendedDependencyTextView;
        private View mExtendedPreviewContainer;
        private ImageView mExtendedPreview;
        private ProgressBar mExtendedPreviewLoading;
        private Future<?> mExtensionFuture;
        private Bitmap mThumbnailBitmap;
        private ImageReceiver mImageReceiver;
        private String[] mPreviewImages = new String[0];
        private boolean mInstallEnabled;
        private String mSelectedLoader;
        private String mSelectedMinecraftVersion;
        private int mSelectedVersionIndex = -1;
        private final ArrayList<Integer> mAvailableVersionIndices = new ArrayList<>();

        public ViewHolder(View view) {
            super(view);
            mPreviewRequests = Glide.with(view.getContext());
            mViewHolderSet.add(this);
            view.setOnClickListener(v -> {
                if (!canOpenDialog()) return;
                if(!hasExtended()){
                    WorkspaceInstallDialog dialog = new WorkspaceInstallDialog(v.getContext(), R.layout.dialog_mod_details, 620);
                    dialog.arrangeDetails();
                    mDetailsDialog = dialog;

                    mExtendedButton = dialog.findViewById(R.id.dialog_mod_install_button);
                    mExtendedLoaderSelector = dialog.findViewById(R.id.dialog_mod_loader_selector);
                    mExtendedLoaderGroup = dialog.findViewById(R.id.dialog_mod_loader_group);
                    mExtendedMinecraftGroup = dialog.findViewById(R.id.dialog_mod_minecraft_group);
                    mExtendedLoaderBadge = dialog.findViewById(R.id.dialog_mod_loader_badge);
                    mExtendedMinecraftSelector = dialog.findViewById(R.id.dialog_mod_minecraft_selector);
                    mExtendedVersionSelector = dialog.findViewById(R.id.dialog_mod_version_selector);
                    mExtendedErrorTextView = dialog.findViewById(R.id.dialog_mod_error);
                    mExtendedDependenciesButton = dialog.findViewById(R.id.dialog_mod_deps_button);
                    mExtendedDependencyTextView = dialog.findViewById(R.id.dialog_mod_dependency);
                    mExtendedPreviewContainer = dialog.findViewById(R.id.dialog_mod_preview_container);
                    mExtendedPreview = dialog.findViewById(R.id.dialog_mod_preview);
                    mExtendedPreviewLoading = dialog.findViewById(R.id.dialog_mod_preview_loading);

                    // Setup dialog basic info
                    ImageView dIcon = dialog.findViewById(R.id.dialog_mod_icon);
                    if(mThumbnailBitmap != null) {
                        dIcon.setImageDrawable(new BitmapDrawable(v.getResources(), mThumbnailBitmap));
                    }
                    ((TextView)dialog.findViewById(R.id.dialog_mod_title)).setText(mModItem.title);
                    mExtendedErrorTextView.setText(getMetadataErrorString(mModItem.contentType));
                    String desc = mModItem.description;
                    ((TextView)dialog.findViewById(R.id.dialog_mod_description)).setText(
                            (desc != null && !desc.isEmpty()) ? desc : v.getContext().getString(R.string.mod_detail_no_description));
                    bindStatsRow(dialog, mModItem);
                    dialog.setOnDismissListener(ignored -> {
                        if (mDetailsDialog == dialog && !dialog.isShowing()) clearPreview();
                    });

                    dialog.findViewById(R.id.dialog_mod_close_button).setOnClickListener(v13 -> dialog.dismiss());

                    mExtendedButton.setOnClickListener(v1 -> {
                        int selectedVersion = getSelectedDetailVersionIndex();
                        if (selectedVersion >= 0) {
                            installSelectedVersion(selectedVersion, false);
                        }
                    });
                    mExtendedDependenciesButton.setOnClickListener(v12 -> {
                        int selectedVersion = getSelectedDetailVersionIndex();
                        if (selectedVersion >= 0) {
                            installSelectedVersion(selectedVersion, true);
                        }
                    });
                    mExtendedLoaderSelector.setOnClickListener(v14 -> showLoaderChooser());
                    mExtendedMinecraftSelector.setOnClickListener(v15 -> showMinecraftVersionChooser());
                    mExtendedVersionSelector.setOnClickListener(v16 -> showContentVersionChooser());
                }

                if(!isExtended()) {
                    if (!showDialog(mDetailsDialog)) return;
                    ModItem source = mModDetail != null ? mModDetail : mModItem;
                    bindPreview(source.previewImageUrls, source.galleryImageUrls);
                }

                if(isExtended() && mModDetail == null && mExtensionFuture == null) { // only reload if no reloads are in progress
                    setDetailedStateDefault();
                    /*
                     * Why do we do this?
                     * The reason is simple: multithreading is difficult as hell to manage
                     * Let me explain:
                     */
                    ModItem requestedItem = mModItem;
                    mExtensionFuture = new SelfReferencingFuture(myFuture -> {
                        /*
                         * While we are sitting in the function below doing networking, the view might have already gotten recycled.
                         * If we didn't use a Future, we would have extended a ViewHolder with completely unrelated content
                         * or with an error that has never actually happened
                         */
                        ModDetail detail = mModpackApi.getModDetails(requestedItem);
                        Tools.runOnUiThread(() -> {
                            /*
                             * Once we enter here, the state we're in is already defined - no view shuffling can happen on the UI
                             * thread while we are on the UI thread ourselves. If we were cancelled, this means that the future
                             * we were supposed to have no longer makes sense, so we return and do not alter the state (since we might
                             * alter the state of an unrelated item otherwise)
                             */
                            if (mReleased || myFuture.isCancelled() || mExtensionFuture != myFuture) return;
                            /*
                             * We do not null the future before returning since this field might already belong to a different item with its
                             * own Future, which we don't want to interfere with.
                             * But if the future is not cancelled, it is the right one for this ViewHolder, and we don't need it anymore, so
                             * let's help GC clean it up once we exit!
                             */
                            mExtensionFuture = null;
                            mModDetail = detail;
                            setStateDetailed(detail);
                        });
                    }).startOnExecutor(PojavApplication.sExecutorService);
                }
            });

            // Define click listener for the ViewHolder's View
            mTitle = view.findViewById(R.id.mod_title_textview);
            mMeta = view.findViewById(R.id.mod_meta_textview);
            mDescription = view.findViewById(R.id.mod_body_textview);
            mIconView = view.findViewById(R.id.mod_thumbnail_imageview);
            mSourceView = view.findViewById(R.id.mod_source_imageview);
        }

        private void closeDetailedView() {
            clearPreview();
            if (mDetailsDialog != null) mDetailsDialog.dismiss();
        }

        private void clearBinding() {
            closeDetailedView();
            if (mDetailsDialog != null) {
                mDetailsDialog.setOnDismissListener(null);
                mDetailsDialog = null;
                mExtendedButton = mExtendedDependenciesButton = null;
                mExtendedLoaderGroup = mExtendedMinecraftGroup = mExtendedPreviewContainer = null;
                mExtendedLoaderBadge = mExtendedLoaderSelector = mExtendedMinecraftSelector = mExtendedVersionSelector = null;
                mExtendedErrorTextView = mExtendedDependencyTextView = null;
                mExtendedPreview = null;
                mExtendedPreviewLoading = null;
            }
            mModItem = null;
            mModDetail = null;
            if(mThumbnailBitmap != null) {
                // ImageView/RenderThread may still hold the drawable in a display list
                // after this holder is rebound. Recycling here causes
                // "Canvas: trying to use a recycled bitmap" during dispatchDraw.
                mIconView.setImageDrawable(null);
                mThumbnailBitmap = null;
            }
            if(mImageReceiver != null) {
                mIconCache.cancelImage(mImageReceiver);
                mImageReceiver = null;
            }
            if(mExtensionFuture != null) {
                /*
                 * Since this method reinitializes the ViewHolder for a new mod, this Future stops being ours, so we cancel it
                 * and null it. The rest is handled above
                 */
                mExtensionFuture.cancel(true);
                mExtensionFuture = null;
            }
            resetVersionSelection();
        }

        /** Display basic info about the moditem */
        public void setStateLimited(ModItem item) {
            if (mModItem == item && isExtended()) {
                updateInstalled();
                return;
            }
            clearBinding();
            mModItem = item;
            mImageReceiver = new ImageReceiver() {
                @Override public void onImageAvailable(Bitmap bitmap) {
                    if (mReleased || mImageReceiver != this) return;
                    mImageReceiver = null;
                    mThumbnailBitmap = bitmap;
                    mIconView.setImageBitmap(bitmap);
                    if (mDetailsDialog != null) {
                        ImageView icon = mDetailsDialog.findViewById(R.id.dialog_mod_icon);
                        icon.setImageBitmap(bitmap);
                    }
                }
            };
            mIconCache.getImage(mImageReceiver, mModItem.getIconCacheTag(), mModItem.imageUrl);
            mSourceView.setImageResource(getSourceDrawable(item.apiSource));
            mTitle.setText(item.title);
            String stats = item.downloadCount > 0 ? "\u2193 " + formatCount(item.downloadCount) : "";
            if (item.followCount > 0) stats += "   \u2661 " + formatCount(item.followCount);
            mMeta.setText(stats.isEmpty() ? buildMeta(item) : stats + "   ·   " + buildMeta(item));
            updateInstalled();
            mDescription.setText(item.description);
        }

        public void updateInstalled() {
            if (mModItem == null) return;
            ImageView action = itemView.findViewById(R.id.bui_download);
            boolean installed = mSearchResultCallback.isInstalled(mModItem.title);
            action.setImageResource(installed ? R.drawable.bui_check : R.drawable.bui_download);
            action.setColorFilter(installed ? 0xff92efd2 : 0xff082429);
            action.setBackground(net.kdt.pojavlaunch.utils.LauncherUi.shape(itemView.getContext(),
                    installed ? 0x2280f0ca : 0xff92efd2, 0, 7));
            action.setContentDescription(itemView.getContext().getString(installed
                    ? R.string.bui_installed : getInstallString(mModItem.contentType)));
        }

        /** Display extended info/interaction about a modpack */
        private void setStateDetailed(ModDetail detailedItem) {
            if(detailedItem != null) {
                bindPreview(detailedItem.previewImageUrls, detailedItem.galleryImageUrls);
                setInstallEnabled(true);
                mExtendedErrorTextView.setVisibility(View.GONE);
                initializeVersionSelection();
            } else {
                setInstallEnabled(false);
                mExtendedErrorTextView.setVisibility(View.VISIBLE);
                mExtendedDependencyTextView.setVisibility(View.GONE);
                mExtendedMinecraftGroup.setVisibility(View.GONE);
                mExtendedVersionSelector.setText(R.string.workspace_dep_missing);
                resetVersionSelection();
                if (mExtendedDependenciesButton != null) {
                    mExtendedDependenciesButton.setEnabled(false);
                }
            }
        }

        private boolean canOpenDialog() {
            if (mReleased || mModItem == null || !itemView.isAttachedToWindow()) return false;
            Context context = itemView.getContext();
            while (context instanceof ContextWrapper) {
                if (context instanceof Activity) {
                    Activity activity = (Activity) context;
                    return !activity.isFinishing() && !activity.isDestroyed();
                }
                context = ((ContextWrapper) context).getBaseContext();
            }
            return false;
        }

        private boolean showDialog(WorkspaceInstallDialog dialog) {
            try {
                dialog.show();
                return true;
            } catch (WindowManager.BadTokenException e) {
                Log.w("BattlyWorkspace", "Window closed before the dialog could open", e);
                return false;
            }
        }

        private void setDetailedStateDefault() {
            setInstallEnabled(false);
            mExtendedErrorTextView.setVisibility(View.GONE);
            mExtendedButton.setText(getInstallString(mModItem.contentType));
            if (mExtendedLoaderSelector != null) mExtendedLoaderSelector.setText(R.string.mod_version_loading);
            mExtendedMinecraftGroup.setVisibility(View.GONE);
            mExtendedVersionSelector.setEnabled(false);
            mExtendedVersionSelector.setText(R.string.mod_version_loading);
            if (mExtendedDependencyTextView != null) {
                mExtendedDependencyTextView.setVisibility(View.VISIBLE);
                mExtendedDependencyTextView.setText(R.string.mod_dependency_loading);
            }
            if (mExtendedDependenciesButton != null) {
                mExtendedDependenciesButton.setEnabled(false);
            }
            resetVersionSelection();
        }

        private boolean hasExtended(){
            return mDetailsDialog != null;
        }

        private boolean isExtended(){
            return hasExtended() && mDetailsDialog.isShowing();
        }

        private int getSourceDrawable(int apiSource) {
            switch (apiSource) {
                case Constants.SOURCE_CURSEFORGE:
                    return R.drawable.ic_curseforge;
                case Constants.SOURCE_MODRINTH:
                    return R.drawable.ic_modrinth;
                default:
                    throw new RuntimeException("Unknown API source");
            }
        }

        private void setInstallEnabled(boolean enabled) {
            mInstallEnabled = enabled;
            updateInstallButtonState();
        }

        private void updateInstallButtonState() {
            if (mExtendedButton != null) {
                boolean enabled = mInstallEnabled && !mTasksRunning;
                mExtendedButton.setEnabled(enabled);
                mExtendedButton.setAlpha(enabled ? 1f : 0.5f);
            }
            if (mExtendedDependenciesButton != null) {
                boolean hasDependencies = false;
                if (mModDetail != null && mSelectedVersionIndex >= 0) {
                    int selected = getSelectedDetailVersionIndex();
                    hasDependencies = mModDetail.versionDependencies != null
                            && selected < mModDetail.versionDependencies.length
                            && mModDetail.versionDependencies[selected] != null
                            && mModDetail.versionDependencies[selected].length > 0;
                }
                mExtendedDependenciesButton.setEnabled(hasDependencies && !mTasksRunning);
            }
        }

        private void updateExtendedVersionState() {
            int selectedPosition = getSelectedDetailVersionIndex();
            if (mModDetail == null || selectedPosition < 0) {
                mExtendedDependencyTextView.setVisibility(View.GONE);
                return;
            }

            int count = getRequiredDependencyCount(selectedPosition);
            boolean relevant = mModDetail.contentType == SearchFilters.TYPE_MOD || count > 0;
            mExtendedDependencyTextView.setVisibility(relevant ? View.VISIBLE : View.GONE);
            mExtendedDependencyTextView.setText(count == 0
                    ? itemView.getContext().getString(R.string.workspace_install_none)
                    : itemView.getContext().getString(R.string.workspace_install_required, count));
            updateInstallButtonState();
        }

        private int getSelectedDetailVersionIndex() {
            return mSelectedVersionIndex;
        }

        private void bindPreview(String[] previewUrls, String[] galleryUrls) {
            if (!isExtended() || mExtendedPreview == null) return;
            String[] thumbnails = sanitizePreviewUrls(previewUrls);
            mPreviewImages = sanitizePreviewUrls(galleryUrls);
            if (mPreviewImages.length == 0) mPreviewImages = thumbnails;
            if (thumbnails.length == 0) thumbnails = mPreviewImages;
            if (thumbnails.length == 0) {
                mPreviewRequests.clear(mExtendedPreview);
                mExtendedPreviewContainer.setVisibility(View.GONE);
                mExtendedPreviewContainer.setOnClickListener(null);
                return;
            }

            TextView counter = mExtendedPreviewContainer.findViewById(R.id.dialog_mod_preview_count);
            counter.setText(itemView.getContext().getString(R.string.mod_detail_gallery_counter, 1, mPreviewImages.length));
            mExtendedPreviewContainer.setVisibility(View.VISIBLE);
            mExtendedPreviewContainer.setFocusable(true);
            mExtendedPreviewContainer.setOnClickListener(v -> showPreviewCarousel());
            loadPreview(mExtendedPreview, mExtendedPreviewLoading, null, thumbnails[0], 512);
        }

        private String[] sanitizePreviewUrls(String[] urls) {
            if (urls == null || urls.length == 0) return new String[0];
            Set<String> valid = new LinkedHashSet<>();
            for (String url : urls) {
                if (url != null && !url.trim().isEmpty()) valid.add(url.trim());
            }
            return valid.toArray(new String[0]);
        }

        private void loadPreview(ImageView image, ProgressBar loading, View retry, String url, int maxSide) {
            mPreviewRequests.clear(image);
            loading.setVisibility(View.VISIBLE);
            if (retry != null) retry.setVisibility(View.GONE);
            // Bound both dimensions at decode time. Only the ImageView scales to the viewport.
            mPreviewRequests.asBitmap().load(url).override(maxSide)
                    .downsample(DownsampleStrategy.AT_MOST).dontTransform()
                    .into(new BitmapImageViewTarget(image) {
                        @Override protected void setResource(Bitmap bitmap) {
                            super.setResource(bitmap);
                            if (bitmap != null) {
                                loading.setVisibility(View.GONE);
                                if (retry != null) retry.setVisibility(View.GONE);
                            }
                        }

                        @Override public void onLoadFailed(Drawable error) {
                            super.onLoadFailed(error);
                            loading.setVisibility(View.GONE);
                            if (retry != null) retry.setVisibility(View.VISIBLE);
                        }
                    });
        }

        private void clearPreview() {
            if (mGalleryDialog != null) {
                mGalleryDialog.dismiss();
                mGalleryDialog = null;
            }
            if (mExtendedPreview != null) mPreviewRequests.clear(mExtendedPreview);
            if (mExtendedPreviewLoading != null) mExtendedPreviewLoading.setVisibility(View.GONE);
            mPreviewImages = new String[0];
        }

        private void showPreviewCarousel() {
            if (!canOpenDialog() || !isExtended() || mGalleryDialog != null || mPreviewImages.length == 0) return;
            Context context = itemView.getContext();
            // The detail request may replace the thumbnail list while this gallery is open.
            String[] images = mPreviewImages.clone();
            WorkspaceInstallDialog dialog = WorkspaceInstallDialog.gallery(context, images.length > 1);
            mGalleryDialog = dialog;
            TextView title = dialog.findViewById(R.id.dialog_mod_gallery_title);
            TextView counter = dialog.findViewById(R.id.dialog_mod_gallery_counter);
            ImageButton previous = dialog.findViewById(R.id.dialog_mod_gallery_previous);
            ImageButton next = dialog.findViewById(R.id.dialog_mod_gallery_next);
            ViewPager2 pager = dialog.findViewById(R.id.dialog_mod_gallery_pager);
            pager.setAdapter(new PreviewCarouselAdapter(images));
            pager.setUserInputEnabled(images.length > 1);
            String name = Tools.isValidString(mModItem.title) ? mModItem.title.trim() : "";
            title.setText(name.isEmpty() ? context.getString(R.string.mod_detail_preview)
                    : context.getString(R.string.mod_detail_gallery_title, name));
            if (pager.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
                previous.setRotation(0);
                next.setRotation(180);
            }

            ViewPager2.OnPageChangeCallback controls = new ViewPager2.OnPageChangeCallback() {
                @Override public void onPageSelected(int position) {
                    counter.setText(context.getString(R.string.mod_detail_gallery_counter,
                            position + 1, images.length));
                    previous.setEnabled(position > 0);
                    previous.setAlpha(previous.isEnabled() ? 1f : 0.35f);
                    next.setEnabled(position < images.length - 1);
                    next.setAlpha(next.isEnabled() ? 1f : 0.35f);
                }
            };
            pager.registerOnPageChangeCallback(controls);
            controls.onPageSelected(pager.getCurrentItem());
            previous.setOnClickListener(v -> {
                int position = pager.getCurrentItem();
                if (position > 0) pager.setCurrentItem(position - 1, true);
            });
            next.setOnClickListener(v -> {
                int position = pager.getCurrentItem();
                if (position + 1 < images.length) pager.setCurrentItem(position + 1, true);
            });
            dialog.findViewById(R.id.dialog_mod_gallery_close).setOnClickListener(v -> dialog.dismiss());
            Runnable dispose = () -> {
                pager.unregisterOnPageChangeCallback(controls);
                pager.setAdapter(null);
                if (mGalleryDialog == dialog) mGalleryDialog = null;
            };
            dialog.setOnDismissListener(ignored -> dispose.run());
            if (!showDialog(dialog)) dispose.run();
        }

        private class PreviewCarouselAdapter extends RecyclerView.Adapter<PreviewPageHolder> {
            private final String[] urls;

            PreviewCarouselAdapter(String[] urls) {
                this.urls = urls;
            }

            @NonNull
            @Override
            public PreviewPageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new PreviewPageHolder(LayoutInflater.from(parent.getContext())
                        .inflate(R.layout.view_mod_preview_page, parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull PreviewPageHolder holder, int position) {
                String url = urls[position];
                holder.retry.setOnClickListener(v -> holder.load(url));
                holder.load(url);
            }

            @Override
            public void onViewRecycled(@NonNull PreviewPageHolder holder) {
                holder.retry.setOnClickListener(null);
                mPreviewRequests.clear(holder.image);
                holder.loading.setVisibility(View.GONE);
            }

            @Override
            public int getItemCount() {
                return urls.length;
            }
        }

        private class PreviewPageHolder extends RecyclerView.ViewHolder {
            private final ImageView image;
            private final ProgressBar loading;
            private final View retry;

            PreviewPageHolder(@NonNull View itemView) {
                super(itemView);
                image = itemView.findViewById(R.id.mod_gallery_page_image);
                loading = itemView.findViewById(R.id.mod_gallery_page_loading);
                retry = itemView.findViewById(R.id.mod_gallery_page_retry);
            }

            void load(String url) {
                loadPreview(image, loading, retry, url, 1536);
            }
        }

        private void initializeVersionSelection() {
            List<String> loaders = WorkspaceVersionSelection.collectLoaders(mModDetail);
            boolean chooseLoader = loaders.size() > 1;
            mExtendedLoaderGroup.setVisibility(chooseLoader ? View.VISIBLE : View.GONE);
            mExtendedLoaderBadge.setVisibility(loaders.size() == 1 ? View.VISIBLE : View.GONE);
            if (loaders.size() == 1) mExtendedLoaderBadge.setText(toLoaderLabel(loaders.get(0)));
            mSelectedMinecraftVersion = mSearchFilters == null ? null : mSearchFilters.mcVersion;
            mSelectedLoader = WorkspaceVersionSelection.preferredLoader(mModDetail, loaders,
                    mSearchFilters == null ? null : mSearchFilters.loader, mSelectedMinecraftVersion);
            mExtendedLoaderSelector.setText(loaders.isEmpty()
                    ? itemView.getContext().getString(R.string.mod_detail_any_loader)
                    : toLoaderLabel(mSelectedLoader));
            bindMinecraftVersions();
        }

        private void bindMinecraftVersions() {
            List<String> versions = WorkspaceVersionSelection.collectMinecraftVersions(mModDetail, mSelectedLoader);
            mExtendedMinecraftGroup.setVisibility(versions.isEmpty() ? View.GONE : View.VISIBLE);
            mDetailsDialog.arrangeFilters(mExtendedLoaderGroup.getVisibility() == View.VISIBLE,
                    !versions.isEmpty(), mExtendedPreviewContainer.getVisibility() == View.VISIBLE);
            if (versions.isEmpty()) {
                mSelectedMinecraftVersion = null;
                mExtendedMinecraftSelector.setText(R.string.mod_detail_choose_minecraft);
                mExtendedMinecraftSelector.setEnabled(false);
            } else {
                if (!versions.contains(mSelectedMinecraftVersion)) mSelectedMinecraftVersion = versions.get(0);
                mExtendedMinecraftSelector.setText(mSelectedMinecraftVersion);
                mExtendedMinecraftSelector.setEnabled(true);
            }
            bindContentVersions();
        }

        private void bindContentVersions() {
            mAvailableVersionIndices.clear();
            mAvailableVersionIndices.addAll(WorkspaceVersionSelection.collectReleaseIndices(
                    mModDetail, mSelectedLoader, mSelectedMinecraftVersion));
            mSelectedVersionIndex = mAvailableVersionIndices.isEmpty() ? -1 : mAvailableVersionIndices.get(0);
            if (mSelectedVersionIndex < 0) {
                mExtendedVersionSelector.setText(R.string.workspace_dep_missing);
                mExtendedVersionSelector.setEnabled(false);
                setInstallEnabled(false);
            } else {
                mExtendedVersionSelector.setText(getVersionDisplayLabel(mSelectedVersionIndex, true));
                mExtendedVersionSelector.setEnabled(true);
                setInstallEnabled(true);
            }
            updateExtendedVersionState();
        }

        private String getVersionDisplayLabel(int detailIndex, boolean recommended) {
            String label = mModDetail.versionNames[detailIndex];
            return recommended
                    ? label + " · " + itemView.getContext().getString(R.string.mod_detail_recommended)
                    : label;
        }

        private void resetVersionSelection() {
            mSelectedLoader = null;
            mSelectedMinecraftVersion = null;
            mSelectedVersionIndex = -1;
            mAvailableVersionIndices.clear();
        }

        private void installSelectedVersion(int selectedVersion, boolean dependenciesOnly) {
            if (mModDetail == null) {
                return;
            }

            if (mModDetail.isModpack || mModDetail.contentType == SearchFilters.TYPE_MODPACK) {
                installIntoProfile(selectedVersion, dependenciesOnly, null);
                return;
            }

            ModDetail detail = mModDetail;
            String loader = mSelectedLoader;
            String game = mSelectedMinecraftVersion;
            showTargetProfileChooser(target -> {
                if (detail != mModDetail || !isExtended()) return;
                if (detail.contentType != SearchFilters.TYPE_MOD) {
                    installIntoProfile(selectedVersion, dependenciesOnly, target);
                    return;
                }
                if (target == null || !WorkspaceVersionSelection.acceptsProfile(target.lastVersionId, loader, game)) {
                    WorkspaceInstallDialog warning = WorkspaceInstallDialog.selection(itemView.getContext(),
                            R.string.android_incompatible_mods_title, R.drawable.bui_layers);
                    warning.message(compatibilityLabel(game, loader) + " ≠ " + (target == null ? "?" : target.lastVersionId));
                    warning.show();
                    return;
                }
                chooseDependencies(detail, selectedVersion, dependenciesOnly, target, loader, game);
            });
        }

        private String compatibilityLabel(String game, String loader) {
            if (!Tools.isValidString(game)) return toLoaderLabel(loader);
            if (!Tools.isValidString(loader)) return itemView.getContext().getString(R.string.content_install_profile_version, game);
            return itemView.getContext().getString(R.string.mod_version_summary, game, toLoaderLabel(loader));
        }

        private void chooseDependencies(ModDetail detail, int index, boolean only,
                                        MinecraftProfile profile, String loader, String game) {
            Context context = itemView.getContext();
            WorkspaceInstallDialog loading = WorkspaceInstallDialog.loading(context);
            PojavApplication.sExecutorService.execute(() -> {
                try {
                    DependencyPlan plan = new DependencyPlan(mModpackApi, detail, index, loader, game);
                    Tools.runOnUiThread(() -> {
                        if (!loading.isShowing()) return;
                        loading.dismiss();
                        if (detail != mModDetail || !isExtended()) return;
                        Runnable install = () -> {
                            if (only) mModpackApi.handleDependenciesInstallation(context, detail, index, profile, plan);
                            else mModpackApi.handleInstallation(context, detail, index, profile, null, plan);
                        };
                        int size = plan.entries.size();
                        if (size == 0 && plan.unavailable.isEmpty()) {
                            if (!only) install.run();
                            return;
                        }
                        WorkspaceInstallDialog choices = WorkspaceInstallDialog.selection(context,
                                R.string.mod_detail_label_deps, R.drawable.bui_boxes);
                        choices.dependencies(plan, detail.title + " · " + compatibilityLabel(game, loader));
                        choices.actions(only ? R.string.mod_dependency_install_button : R.string.mod_install_button, () -> {
                            List<String> skipped = new ArrayList<>(plan.unavailable);
                            for (DependencyPlan.Entry entry : plan.entries) {
                                if (entry.required && !entry.selected) skipped.add(entry.detail.title);
                            }
                            if (skipped.isEmpty() || only) {
                                install.run();
                                return;
                            }
                            WorkspaceInstallDialog warning = WorkspaceInstallDialog.selection(context,
                                    R.string.global_warning, R.drawable.bui_boxes);
                            warning.message(context.getString(R.string.workspace_dep_warning)
                                    + "\n\n" + android.text.TextUtils.join("\n", skipped));
                            warning.actions(R.string.mod_install_button, install);
                            warning.show();
                        });
                        choices.show();
                    });
                } catch (RuntimeException error) {
                    Tools.runOnUiThread(() -> {
                        if (!loading.isShowing()) return;
                        loading.dismiss();
                        if (isExtended()) Tools.showErrorRemote(context, R.string.mod_dependency_install_failed, error);
                    });
                }
            });
        }

        private void installIntoProfile(int selectedVersion, boolean dependenciesOnly, MinecraftProfile targetProfile) {
            if (dependenciesOnly) {
                mModpackApi.handleDependenciesInstallation(itemView.getContext(), mModDetail, selectedVersion, targetProfile);
            } else {
                Runnable onOpen = mModDetail.isModpack
                        || mModDetail.contentType == SearchFilters.TYPE_MODPACK
                        ? this::closeDetailedView : null;
                mModpackApi.handleInstallation(itemView.getContext(), mModDetail,
                        selectedVersion, targetProfile, onOpen);
            }
        }

        private void showTargetProfileChooser(ProfileSelectionCallback callback) {
            LauncherProfiles.load();
            if (mSearchFilters != null && Tools.isValidString(mSearchFilters.targetProfile)) {
                MinecraftProfile selected = LauncherProfiles.mainProfileJson.profiles.get(mSearchFilters.targetProfile);
                if (selected != null && (mModDetail.contentType != SearchFilters.TYPE_MOD ||
                        WorkspaceVersionSelection.acceptsProfile(selected.lastVersionId, mSelectedLoader, mSelectedMinecraftVersion))) {
                    callback.onProfileSelected(selected);
                    return;
                }
            }
            if (LauncherProfiles.mainProfileJson == null
                    || LauncherProfiles.mainProfileJson.profiles == null
                    || LauncherProfiles.mainProfileJson.profiles.isEmpty()) {
                android.widget.Toast.makeText(
                        itemView.getContext(),
                        R.string.content_install_no_profiles,
                        android.widget.Toast.LENGTH_SHORT
                ).show();
                return;
            }

            WorkspaceInstallDialog dialog = WorkspaceInstallDialog.selection(itemView.getContext(),
                    R.string.content_install_select_profile_title, R.drawable.bui_layers);
            dialog.message(itemView.getContext().getString(R.string.content_install_select_profile_subtitle));
            LinearLayout container = dialog.findViewById(R.id.workspace_selection_rows);

            List<Map.Entry<String, MinecraftProfile>> profiles =
                    new ArrayList<>(LauncherProfiles.mainProfileJson.profiles.entrySet());
            Collections.sort(profiles, (left, right) ->
                    getProfileDisplayName(left).compareToIgnoreCase(getProfileDisplayName(right)));

            String currentProfileKey = LauncherPreferences.DEFAULT_PREF == null
                    ? null
                    : LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");

            for (Map.Entry<String, MinecraftProfile> entry : profiles) {
                View row = LayoutInflater.from(itemView.getContext())
                        .inflate(R.layout.item_instance_selector, container, false);
                MinecraftProfile profile = entry.getValue();
                TextView name = row.findViewById(R.id.instance_selector_item_name);
                TextView version = row.findViewById(R.id.instance_selector_item_version);
                TextView path = row.findViewById(R.id.instance_selector_item_path);
                TextView current = row.findViewById(R.id.instance_selector_item_current);

                name.setText(getProfileDisplayName(entry));
                version.setText(itemView.getContext().getString(
                        R.string.content_install_profile_version,
                        profile == null || !Tools.isValidString(profile.lastVersionId)
                                ? itemView.getContext().getString(R.string.launcher_version_unknown)
                                : profile.lastVersionId
                ));
                path.setText(Tools.getGameDirPath(profile == null ? LauncherProfiles.getCurrentProfile() : profile).getPath());
                current.setVisibility(entry.getKey().equals(currentProfileKey) ? View.VISIBLE : View.GONE);
                row.setOnClickListener(v -> {
                    callback.onProfileSelected(profile);
                    dialog.dismiss();
                });
                container.addView(row);
            }

            dialog.show();
        }

        private String getProfileDisplayLabel(Map.Entry<String, MinecraftProfile> entry) {
            MinecraftProfile profile = entry.getValue();
            String version = profile == null || !Tools.isValidString(profile.lastVersionId)
                    ? itemView.getContext().getString(R.string.launcher_version_unknown)
                    : profile.lastVersionId;
            return itemView.getContext().getString(
                    R.string.content_install_profile_label,
                    getProfileDisplayName(entry),
                    version
            );
        }

        private String getProfileDisplayName(Map.Entry<String, MinecraftProfile> entry) {
            MinecraftProfile profile = entry.getValue();
            if (profile != null && Tools.isValidString(profile.name)) {
                return profile.name;
            }
            return entry.getKey();
        }

        private void showLoaderChooser() {
            if (mModDetail == null) return;
            List<String> loaders = WorkspaceVersionSelection.collectLoaders(mModDetail);
            if (loaders.isEmpty()) return;
            String[] labels = new String[loaders.size()];
            int checked = 0;
            for (int i = 0; i < loaders.size(); i++) {
                labels[i] = toLoaderLabel(loaders.get(i));
                if (loaders.get(i).equalsIgnoreCase(mSelectedLoader)) checked = i;
            }
            showSearchableChooser(R.string.search_filter_loader_label, 0, java.util.Arrays.asList(labels), checked, which -> {
                mSelectedLoader = loaders.get(which);
                mExtendedLoaderSelector.setText(labels[which]);
                mSelectedMinecraftVersion = null;
                bindMinecraftVersions();
            });
        }

        private void showMinecraftVersionChooser() {
            List<String> versions = WorkspaceVersionSelection.collectMinecraftVersions(mModDetail, mSelectedLoader);
            showSearchableChooser(R.string.fabric_dl_game_version,
                    R.string.mod_detail_search_minecraft, versions,
                    versions.indexOf(mSelectedMinecraftVersion), position -> {
                        mSelectedMinecraftVersion = versions.get(position);
                        mExtendedMinecraftSelector.setText(mSelectedMinecraftVersion);
                        bindContentVersions();
                    });
        }

        private void showContentVersionChooser() {
            if (mModDetail == null || mAvailableVersionIndices.isEmpty()) return;
            ArrayList<String> labels = new ArrayList<>();
            int selectedPosition = 0;
            for (int i = 0; i < mAvailableVersionIndices.size(); i++) {
                int detailIndex = mAvailableVersionIndices.get(i);
                labels.add(getVersionDisplayLabel(detailIndex, i == 0));
                if (detailIndex == mSelectedVersionIndex) selectedPosition = i;
            }
            showSearchableChooser(R.string.mod_detail_label_version,
                    R.string.mod_detail_search_content_version, labels, selectedPosition, position -> {
                        mSelectedVersionIndex = mAvailableVersionIndices.get(position);
                        mExtendedVersionSelector.setText(labels.get(position));
                        updateExtendedVersionState();
                    });
        }

        private void showSearchableChooser(int titleRes, int hintRes, List<String> labels,
                                           int selectedPosition, ChoiceListener listener) {
            if (labels == null || labels.isEmpty()) return;
            Context context = itemView.getContext();
            WorkspaceInstallDialog dialog = WorkspaceInstallDialog.selection(context, titleRes, R.drawable.bui_layers);
            dialog.findViewById(R.id.workspace_selection_scroll).setVisibility(View.GONE);
            View results = dialog.findViewById(R.id.workspace_selection_results);
            results.setVisibility(View.VISIBLE);
            EditText search = dialog.findViewById(R.id.workspace_selection_search);
            if (hintRes != 0) {
                search.setHint(hintRes);
                search.setVisibility(View.VISIBLE);
                results.getLayoutParams().height = dp(context, Math.min(320, Math.max(100, labels.size() * 52)));
            }
            ListView list = dialog.findViewById(R.id.workspace_selection_list);
            list.setFastScrollEnabled(labels.size() > 20);
            list.setEmptyView(dialog.findViewById(R.id.workspace_selection_empty));
            ChoiceAdapter adapter = new ChoiceAdapter(context, labels, selectedPosition);
            list.setAdapter(adapter);
            if (selectedPosition >= 0) list.setSelection(selectedPosition);
            ModDetail detail = mModDetail;
            list.setOnItemClickListener((parent, view, position, id) -> {
                int sourcePosition = adapter.getSourcePosition(position);
                if (sourcePosition < 0 || detail != mModDetail || !isExtended()) return;
                listener.onChoice(sourcePosition);
                dialog.dismiss();
            });
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    adapter.filter(s == null ? "" : s.toString());
                    list.setSelection(0);
                }
                @Override public void afterTextChanged(Editable s) { }
            });
            search.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId != EditorInfo.IME_ACTION_SEARCH && actionId != EditorInfo.IME_ACTION_DONE) {
                    return false;
                }
                Tools.hideKeyboard(v);
                return true;
            });
            dialog.show();
        }

        private int dp(Context context, int value) {
            return Math.round(value * context.getResources().getDisplayMetrics().density);
        }

        private class ChoiceAdapter extends BaseAdapter {
            private final Context context;
            private final List<String> labels;
            private final int selectedPosition;
            private List<Integer> visiblePositions;

            ChoiceAdapter(Context context, List<String> labels, int selectedPosition) {
                this.context = context;
                this.labels = labels;
                this.selectedPosition = selectedPosition;
                this.visiblePositions = WorkspaceVersionSelection.filterPositions(labels, "");
            }

            void filter(String query) {
                visiblePositions = WorkspaceVersionSelection.filterPositions(labels, query);
                notifyDataSetChanged();
            }

            int getSourcePosition(int position) {
                return position >= 0 && position < visiblePositions.size()
                        ? visiblePositions.get(position) : -1;
            }

            @Override public int getCount() { return visiblePositions.size(); }
            @Override public String getItem(int position) { return labels.get(getSourcePosition(position)); }
            @Override public long getItemId(int position) { return getSourcePosition(position); }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView row = convertView instanceof TextView ? (TextView) convertView : new TextView(context);
                int sourcePosition = getSourcePosition(position);
                row.setText(labels.get(sourcePosition));
                boolean selected = sourcePosition == selectedPosition;
                row.setTextColor(selected ? LauncherUi.MINT : 0xffffffff);
                row.setTextSize(13);
                row.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setMinHeight(dp(context, 44));
                row.setPaddingRelative(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9));
                row.setCompoundDrawablePadding(dp(context, 8));
                row.setCompoundDrawablesRelative(null, null,
                        selected ? LauncherUi.icon(context, R.drawable.bui_check, 17, LauncherUi.MINT) : null, null);
                row.setBackground(LauncherUi.shape(context, selected ? 0xff203d3a : 0xff19252c,
                        selected ? LauncherUi.MINT : 0, 7));
                return row;
            }
        }

        private int getRequiredDependencyCount(int selectedPosition) {
            if (mModDetail == null || mModDetail.versionDependencies == null || selectedPosition < 0 || selectedPosition >= mModDetail.versionDependencies.length) {
                return 0;
            }
            int count = 0;
            ModDependency[] dependencies = mModDetail.versionDependencies[selectedPosition];
            if (dependencies == null) return 0;
            for (ModDependency dependency : dependencies) {
                if (dependency != null && dependency.required) {
                    count++;
                }
            }
            return count;
        }

        private String buildMeta(ModItem item) {
            String sourceName = item.apiSource == Constants.SOURCE_MODRINTH ? "Modrinth" : "CurseForge";
            String loaderSummary = buildLoaderSummary(item.loaders);
            return sourceName + " · " + loaderSummary;
        }

        private void bindStatsRow(WorkspaceInstallDialog dialog, ModItem item) {
            Context context = itemView.getContext();
            TextView source = dialog.findViewById(R.id.dialog_mod_source);
            boolean modrinth = item.apiSource == Constants.SOURCE_MODRINTH;
            String name = modrinth ? "Modrinth" : "CurseForge";
            source.setContentDescription(name);
            if (!dialog.compact()) source.setText(name);
            source.setCompoundDrawablesRelative(LauncherUi.icon(context, getSourceDrawable(item.apiSource), 18, 0),
                    null, dialog.compact() ? null : LauncherUi.icon(context, R.drawable.bui_external_link, 14, LauncherUi.MINT), null);
            source.setOnClickListener(v -> {
                String url = (modrinth ? "https://modrinth.com/project/" : "https://www.curseforge.com/projects/")
                        + Uri.encode(item.id);
                try {
                    context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (android.content.ActivityNotFoundException error) {
                    Tools.showErrorRemote(context, R.string.global_error, error);
                }
            });
            bindCount(dialog.findViewById(R.id.dialog_mod_downloads), item.downloadCount,
                    R.drawable.bui_download, R.string.bui_downloads);
            bindCount(dialog.findViewById(R.id.dialog_mod_follows), item.followCount,
                    R.drawable.bui_heart, R.string.workspace_install_follows);
        }

        private void bindCount(TextView label, long count, int icon, int description) {
            if (count <= 0) return;
            Context context = label.getContext();
            label.setCompoundDrawablesRelative(LauncherUi.icon(context, icon, 14, LauncherUi.MUTED), null, null, null);
            label.setText(formatCount(count));
            label.setContentDescription(context.getString(description) + ": " + count);
            label.setPaddingRelative(0, 0, dp(context, 11), 0);
            label.setVisibility(View.VISIBLE);
        }

        private String formatCount(long count) {
            if (count >= 1_000_000) return String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0);
            if (count >= 1_000) return String.format(java.util.Locale.US, "%.1fK", count / 1_000.0);
            return String.valueOf(count);
        }

        private String buildLoaderSummary(String[] loaders) {
            if (loaders == null || loaders.length == 0) {
                return itemView.getContext().getString(R.string.search_filter_loader_any);
            }
            java.util.ArrayList<String> labels = new java.util.ArrayList<>();
            for (String loader : loaders) {
                if (!Tools.isValidString(loader)) continue;
                String label = toLoaderLabel(loader);
                if (!labels.contains(label)) labels.add(label);
            }
            return labels.isEmpty()
                    ? itemView.getContext().getString(R.string.search_filter_loader_any)
                    : android.text.TextUtils.join(", ", labels);
        }

        private String toLoaderLabel(String loader) {
            if (!Tools.isValidString(loader)) {
                return itemView.getContext().getString(R.string.search_filter_loader_any);
            }
            if ("forge".equalsIgnoreCase(loader)) return "Forge";
            if ("fabric".equalsIgnoreCase(loader)) return "Fabric";
            if ("quilt".equalsIgnoreCase(loader)) return "Quilt";
            if ("neoforge".equalsIgnoreCase(loader)) return "NeoForge";
            if ("iris".equalsIgnoreCase(loader)) return "Iris";
            if ("optifine".equalsIgnoreCase(loader)) return "OptiFine";
            return loader;
        }

        private int getInstallString(int contentType) {
            switch (contentType) {
                case SearchFilters.TYPE_MOD:
                    return R.string.mod_install_button;
                case SearchFilters.TYPE_RESOURCEPACK:
                    return R.string.resourcepack_install_button;
                case SearchFilters.TYPE_SHADER:
                    return R.string.shader_install_button;
                case SearchFilters.TYPE_DATAPACK:
                    return R.string.datapack_install_button;
                case SearchFilters.TYPE_WORLD:
                    return R.string.world_install_button;
                case SearchFilters.TYPE_MODPACK:
                default:
                    return R.string.modpack_install_button;
            }
        }

        private int getMetadataErrorString(int contentType) {
            switch (contentType) {
                case SearchFilters.TYPE_MOD:
                    return R.string.search_mod_download_error;
                case SearchFilters.TYPE_RESOURCEPACK:
                    return R.string.search_resourcepack_download_error;
                case SearchFilters.TYPE_SHADER:
                    return R.string.search_shader_download_error;
                case SearchFilters.TYPE_DATAPACK:
                    return R.string.search_datapack_download_error;
                case SearchFilters.TYPE_WORLD:
                    return R.string.search_world_download_error;
                case SearchFilters.TYPE_MODPACK:
                default:
                    return R.string.search_modpack_download_error;
            }
        }

    }

    /**
     * The view holder used to hold the progress bar at the end of the list
     */
    private static class LoadingViewHolder extends RecyclerView.ViewHolder {
        public LoadingViewHolder(View view) {
            super(view);
        }
    }

    private static class NativeAdViewHolder extends RecyclerView.ViewHolder {
        private final FrameLayout mContainer;

        NativeAdViewHolder(FrameLayout container) {
            super(container);
            mContainer = container;
        }

        void bind(NativeAd ad) {
            mContainer.removeAllViews();
            mContainer.addView(BattlyNativeAdHelper.createCatalogCardView(
                    mContainer.getContext(), ad));
        }
    }

    private class SearchApiTask implements SelfReferencingFuture.FutureInterface {
        private final SearchFilters mSearchFilters;
        private final SearchResult mPreviousResult;

        private SearchApiTask(SearchFilters searchFilters, SearchResult previousResult) {
            this.mSearchFilters = searchFilters;
            this.mPreviousResult = previousResult;
        }

        @SuppressLint("NotifyDataSetChanged")
        @Override
        public void run(Future<?> myFuture) {
            SearchResult result = mModpackApi.searchMod(mSearchFilters, mPreviousResult);
            ModItem[] resultModItems = result != null ? result.results : null;
            if(resultModItems != null && resultModItems.length != 0 && mPreviousResult != null) {
                ModItem[] newModItems = new ModItem[resultModItems.length + mModItems.length];
                System.arraycopy(mModItems, 0, newModItems, 0, mModItems.length);
                System.arraycopy(resultModItems, 0, newModItems, mModItems.length, resultModItems.length);
                resultModItems = newModItems;
            }
            ModItem[] finalModItems = resultModItems;
            Tools.runOnUiThread(() -> runWhenRecyclerIdle(() -> {
                if(myFuture.isCancelled() || mReleased) return;
                mTaskInProgress = null;
                if(finalModItems == null) {
                    mSearchResultCallback.onSearchError(SearchResultCallback.ERROR_INTERNAL);
                }else if(finalModItems.length == 0) {
                    if(mPreviousResult != null) {
                        mLastPage = true;
                        notifyItemChanged(mModItems.length);
                        mSearchResultCallback.onSearchFinished();
                        return;
                    }
                    mSearchResultCallback.onSearchError(SearchResultCallback.ERROR_NO_RESULTS);
                }else{
                    mSearchResultCallback.onSearchFinished();
                }
                mCurrentResult = result;
                if(finalModItems == null) {
                    mModItems = MOD_ITEMS_EMPTY;
                    notifyDataSetChanged();
                    return;
                }
                mModItems = finalModItems;
                mLoadedPageCount++;
                rebuildAdPositions();
                requestAdsForLoadedPages();
                mLastPage = result != null
                        && result.totalResultCount > 0
                        && mModItems.length >= result.totalResultCount;

                // The final loading cell changes position whenever a page is appended.
                // A range notification based on the total list length corrupts RecyclerView's
                // item accounting and can leave later pages unbound. Rebind the small catalog
                // grid from its authoritative array instead.
                notifyDataSetChanged();
                if (mPreviousResult == null && mModItems.length > 0) {
                    net.kdt.pojavlaunch.utils.LauncherMotion.results(mRecyclerView.get());
                }
            }));
        }
    }

    public interface SearchResultCallback {
        default boolean isInstalled(String title) { return false; }
        int ERROR_INTERNAL = 0;
        int ERROR_NO_RESULTS = 1;
        void onSearchFinished();
        void onSearchError(int error);
    }
}
