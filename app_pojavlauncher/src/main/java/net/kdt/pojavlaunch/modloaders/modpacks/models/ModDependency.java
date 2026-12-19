package net.kdt.pojavlaunch.modloaders.modpacks.models;

public class ModDependency {
    public final String projectId;
    public final String displayName;
    public final boolean required;
    public final String versionId;

    public ModDependency(String projectId, String displayName, boolean required) {
        this(projectId, displayName, required, null);
    }

    public ModDependency(String projectId, String displayName, boolean required, String versionId) {
        this.versionId = versionId;
        this.projectId = projectId;
        this.displayName = displayName;
        this.required = required;
    }
}
