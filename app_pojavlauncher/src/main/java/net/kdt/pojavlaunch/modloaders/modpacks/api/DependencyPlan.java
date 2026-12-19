package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.modloaders.modpacks.WorkspaceVersionSelection;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModDependency;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModDetail;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Resolve once, then install exactly the files shown to the user. */
public final class DependencyPlan {
    public static final class Entry {
        public final ModDetail detail;
        public final int index;
        public boolean required;
        public boolean selected;
        private final List<Entry> children = new ArrayList<>();

        Entry(ModDetail detail, int index) {
            this.detail = detail;
            this.index = index;
        }

        void require() {
            if (required) return;
            required = selected = true;
            for (Entry child : children) child.require();
        }
    }

    public final List<Entry> entries = new ArrayList<>();
    public final List<String> unavailable = new ArrayList<>();
    private final Map<String, Entry> projects = new HashMap<>();
    private final ModpackApi api;
    private final String loader;
    private final String game;

    public DependencyPlan(ModpackApi source, ModDetail root, int index, String loader, String game) {
        this.loader = loader;
        this.game = game;
        api = source instanceof CommonApi ? ((CommonApi) source).getModpackApi(root.apiSource) : source;
        projects.put(root.id, null);
        Entry parent = new Entry(root, index);
        resolve(parent, true);
        parent.require();
    }

    private void resolve(Entry parent, boolean root) {
        ModDetail base = parent.detail;
        if (base.versionDependencies == null || parent.index >= base.versionDependencies.length) return;
        ModDependency[] deps = base.versionDependencies[parent.index];
        if (deps == null) return;
        for (ModDependency dep : deps) {
            if (dep == null || dep.projectId == null || (!root && !dep.required)) continue;
            Entry entry = projects.get(dep.projectId);
            if (!projects.containsKey(dep.projectId)) {
                if (projects.size() >= 128) throw new IllegalStateException("Dependency limit exceeded");
                ModItem item = api.getModById(base.contentType, dep.projectId);
                ModDetail detail = item == null ? null : api.getModDetails(item);
                int index = detail == null ? -1 : WorkspaceVersionSelection.dependencyIndex(
                        detail, loader, game, dep.versionId);
                if (index < 0) {
                    if (dep.required) unavailable.add(item == null ? dep.projectId : item.title);
                    continue;
                }
                entry = new Entry(detail, index);
                projects.put(dep.projectId, entry);
                resolve(entry, false);
                entries.add(entry);
            }
            if (entry == null) continue;
            if (dep.versionId != null && (entry.detail.versionIds == null
                    || !dep.versionId.equals(entry.detail.versionIds[entry.index]))) {
                throw new IllegalStateException("Conflicting dependency: " + entry.detail.title);
            }
            if (dep.required) parent.children.add(entry);
        }
    }

    public void select(int position, boolean selected) {
        Entry entry = entries.get(position);
        if (entry.selected == selected) return;
        entry.selected = selected;
        if (selected) {
            for (Entry child : entry.children) select(entries.indexOf(child), true);
        }
    }
}
