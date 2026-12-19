package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.modloaders.modpacks.models.Constants;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;

import java.net.URI;
import java.util.Locale;

final class WorkspaceProjectQuery {
    final int source;
    final int type;
    final String id;
    final boolean slug;

    private WorkspaceProjectQuery(int source, int type, String id, boolean slug) {
        this.source = source;
        this.type = type;
        this.id = id;
        this.slug = slug;
    }

    static WorkspaceProjectQuery parse(String query, int source, int type) {
        if (query == null) return null;
        String value = query.trim();
        if (value.startsWith("#")) value = value.substring(1);
        if (source == Constants.SOURCE_CURSEFORGE && value.matches("[0-9]{1,10}")) {
            return new WorkspaceProjectQuery(source, type, value, false);
        }
        if (source == Constants.SOURCE_MODRINTH && value.matches("[a-zA-Z0-9]{8}")) {
            return new WorkspaceProjectQuery(source, type, value, false);
        }
        try {
            URI uri = URI.create(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                    || uri.getPort() != -1 || uri.getHost() == null) return null;
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            String[] path = uri.getRawPath().split("/");
            boolean mr = host.equals("modrinth.com") || host.equals("www.modrinth.com");
            boolean cf = host.equals("curseforge.com") || host.equals("www.curseforge.com");
            if (!mr && !cf) return null;
            int offset = cf ? 2 : 1;
            if (path.length <= offset + 1 || (cf && !"minecraft".equals(path[1]))
                    || !path[offset + 1].matches("[a-zA-Z0-9_-]{1,128}")) return null;
            int linkedType;
            switch (path[offset]) {
                case "mod": case "mc-mods": linkedType = SearchFilters.TYPE_MOD; break;
                case "modpack": case "modpacks": linkedType = SearchFilters.TYPE_MODPACK; break;
                case "resourcepack": case "texture-packs": linkedType = SearchFilters.TYPE_RESOURCEPACK; break;
                case "shader": case "shaders": linkedType = SearchFilters.TYPE_SHADER; break;
                case "datapack": case "data-packs": linkedType = SearchFilters.TYPE_DATAPACK; break;
                case "worlds": if (!cf) return null; linkedType = SearchFilters.TYPE_WORLD; break;
                default: return null;
            }
            return new WorkspaceProjectQuery(mr ? Constants.SOURCE_MODRINTH : Constants.SOURCE_CURSEFORGE,
                    linkedType, path[offset + 1], cf);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
