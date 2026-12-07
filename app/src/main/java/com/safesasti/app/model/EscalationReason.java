package com.safesasti.app.model;

/** Predefined incident reasons and their required priorities. */
public enum EscalationReason {
    ASSISTANCE_DELAYED(EscalationPriority.HIGH),
    SITUATION_WORSENING(EscalationPriority.URGENT),
    IMMEDIATE_THREAT_TO_LIFE(EscalationPriority.CRITICAL),
    ADDITIONAL_CASUALTIES(EscalationPriority.URGENT),
    OTHER(EscalationPriority.HIGH);

    private final EscalationPriority priority;

    EscalationReason(EscalationPriority priority) {
        this.priority = priority;
    }

    public EscalationPriority getPriority() {
        return priority;
    }
}
