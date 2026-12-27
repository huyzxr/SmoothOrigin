package com.huyzxr.smoothorigin;

import java.util.List;

/**
 * The root module that stops vivo's thermal services. They lower the clocks of a warm phone, which this module cannot
 * prevent, so the app asks for it.
 */
final class ThermalKiller {
    static final String REPOSITORY = "vivo-iqoo-thermal-killer";
    private static final List<String> SERVICES =
            List.of("thermal-engine", "thermal-engine-v2", "vendor.thermal-engine");

    private ThermalKiller() {
    }

    /**
     * Seen from what it does, because its files are out of reach even for the system. A phone without these services
     * has nothing to stop and counts as well.
     */
    static boolean isWorking() throws ReflectiveOperationException {
        for (String service : SERVICES) {
            if ("running".equals(Sys.serviceState(service))) {
                return false;
            }
        }
        return true;
    }
}
