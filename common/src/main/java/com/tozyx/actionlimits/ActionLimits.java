package com.tozyx.actionlimits;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;



public final class ActionLimits {
    public static final String MOD_ID = "actionlimits";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);


    private ActionLimits() {
    }

    public static void init() {
        LOGGER.info("Initializing Action Limits");
    }
}
