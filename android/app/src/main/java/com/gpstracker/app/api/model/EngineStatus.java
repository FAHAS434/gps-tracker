package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Réponse de GET /vehicles/{id}/engine-commands. */
public class EngineStatus {
    @SerializedName("engine_stopped")
    public boolean engineStopped;

    public List<EngineCommand> commands;
}
