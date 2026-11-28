package com.gpstracker.app.api.model;

import java.util.List;

/** Corps de POST /alerts/mark-read. ids = null : toutes les alertes. */
public class MarkReadRequest {
    public final List<Integer> ids;

    public MarkReadRequest(List<Integer> ids) {
        this.ids = ids;
    }
}
