package dev.mahi.webguard;

import java.lang.reflect.Method;

/**
 * Reflection bridge to baritone.api. No compile-time dependency, so any 26.x community build links.
 * Names used: BaritoneAPI.getProvider(), getPrimaryBaritone(), getCommandManager(),
 * ICommandManager.execute(String), getInputOverrideHandler(), setInputForceState(Input, boolean).
 */
final class BaritoneLink {

    private final Method getProvider;
    private final Method getPrimary;
    private final Method getCommandManager;
    private final Method execute;
    private final Method getInputHandler;
    private final Method setForceState;
    private final Object clickRight;

    private BaritoneLink(Method getProvider, Method getPrimary, Method getCommandManager,
                         Method execute, Method getInputHandler, Method setForceState,
                         Object clickRight) {
        this.getProvider = getProvider;
        this.getPrimary = getPrimary;
        this.getCommandManager = getCommandManager;
        this.execute = execute;
        this.getInputHandler = getInputHandler;
        this.setForceState = setForceState;
        this.clickRight = clickRight;
    }

    static BaritoneLink tryCreate() {
        try {
            Class<?> api = Class.forName("baritone.api.BaritoneAPI");
            Method getProvider = api.getMethod("getProvider");
            Object provider = getProvider.invoke(null);
            Method getPrimary = find(provider.getClass(), "getPrimaryBaritone", 0);
            Object primary = getPrimary.invoke(provider);
            Method getCommandManager = find(primary.getClass(), "getCommandManager", 0);
            Object commandManager = getCommandManager.invoke(primary);
            Method execute = find(commandManager.getClass(), "execute", 1);

            Method getInputHandler = null;
            Method setForceState = null;
            Object clickRight = null;
            try {
                Class<?> inputCls = Class.forName("baritone.api.utils.input.Input");
                for (Object k : inputCls.getEnumConstants()) {
                    if (((Enum<?>) k).name().equals("CLICK_RIGHT")) clickRight = k;
                }
                getInputHandler = find(primary.getClass(), "getInputOverrideHandler", 0);
                Object handler = getInputHandler.invoke(primary);
                setForceState = find(handler.getClass(), "setInputForceState", 2);
                if (clickRight == null) {
                    getInputHandler = null;
                    setForceState = null;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                getInputHandler = null;
                setForceState = null;
                clickRight = null;
                WebGuardMod.LOG.warn("baritone input override unavailable: {}", e.toString());
            }
            return new BaritoneLink(getProvider, getPrimary, getCommandManager, execute,
                    getInputHandler, setForceState, clickRight);
        } catch (ClassNotFoundException e) {
            return null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            WebGuardMod.LOG.warn("baritone link failed: {}", e.toString());
            return null;
        }
    }

    boolean execute(String command) {
        try {
            Object commandManager = getCommandManager.invoke(primary());
            Object result = execute.invoke(commandManager, command);
            return !(result instanceof Boolean b) || b;
        } catch (ReflectiveOperationException | RuntimeException e) {
            WebGuardMod.LOG.warn("baritone command '{}' failed: {}", command, e.toString());
            return false;
        }
    }

    void forceRightClick(boolean down) {
        if (setForceState == null || getInputHandler == null) return;
        try {
            Object handler = getInputHandler.invoke(primary());
            setForceState.invoke(handler, clickRight, down);
        } catch (ReflectiveOperationException | RuntimeException e) {
            WebGuardMod.LOG.warn("baritone input override failed: {}", e.toString());
        }
    }

    private Object primary() throws ReflectiveOperationException {
        return getPrimary.invoke(getProvider.invoke(null));
    }

    private static Method find(Class<?> type, String name, int argc) throws NoSuchMethodException {
        for (Method m : type.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == argc) {
                try {
                    m.setAccessible(true);
                } catch (RuntimeException ignored) {
                    // public method on a public type works without it
                }
                return m;
            }
        }
        throw new NoSuchMethodException(type.getName() + "#" + name + "/" + argc);
    }
}
