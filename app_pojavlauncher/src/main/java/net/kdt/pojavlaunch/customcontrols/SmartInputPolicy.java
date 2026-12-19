package net.kdt.pojavlaunch.customcontrols;

/** Connection changes pick a starting layout. Actual input breaks ties. */
final class SmartInputPolicy {
    enum Type { TOUCH, DESKTOP, GAMEPAD }

    private boolean desktop, gamepad;
    private Type active;
    private Type manual;
    private String session;

    SmartInputPolicy(String session) {
        this.session = session;
    }

    Type active() {
        return active;
    }

    boolean devices(boolean enabled, boolean hasDesktop, boolean hasGamepad) {
        Type next = active;
        if (!enabled) next = null;
        else if (hasDesktop && !desktop) next = Type.DESKTOP;
        else if (hasGamepad && !gamepad) next = Type.GAMEPAD;
        else if (active == null || (active == Type.DESKTOP && !hasDesktop)
                || (active == Type.GAMEPAD && !hasGamepad)) {
            next = hasDesktop ? Type.DESKTOP : hasGamepad ? Type.GAMEPAD : Type.TOUCH;
        }
        desktop = enabled && hasDesktop;
        gamepad = enabled && hasGamepad;
        return select(next);
    }

    boolean input(Type type) {
        if (active == null || (type == Type.DESKTOP && !desktop)
                || (type == Type.GAMEPAD && !gamepad)) return false;
        return select(type);
    }

    private boolean select(Type type) {
        if (active == type) return false;
        active = type;
        manual = null;
        return true;
    }

    void manualSelection(String path) {
        session = path;
        manual = active;
    }

    String target(String configured) {
        return active == null || manual == active || configured == null ? session : configured;
    }

    static int sensitivity(int percent) {
        return percent >= 25 && percent <= 300 ? percent : 0;
    }

    static boolean deliberateAxis(float value) {
        return Math.abs(value) >= 0.35f;
    }
}
