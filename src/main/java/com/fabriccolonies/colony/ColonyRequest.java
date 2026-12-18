package com.fabriccolonies.colony;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Represents a live or fulfilled request from a colonist shown on the Town Hall Request Board.
 * Open requests appear normally; fulfilled requests appear crossed out (strikethrough) in green.
 */
public class ColonyRequest {
    private final int id;
    private final UUID colonistUuid;
    private final String colonistName;
    private final String jobId;
    private final String requestKey;
    private String detail;
    private boolean resolved;

    public ColonyRequest(int id, UUID colonistUuid, String colonistName, String jobId, String requestKey, boolean resolved) {
        this(id, colonistUuid, colonistName, jobId, requestKey, "", resolved);
    }

    public ColonyRequest(int id, UUID colonistUuid, String colonistName, String jobId, String requestKey, String detail, boolean resolved) {
        this.id = id;
        this.colonistUuid = colonistUuid;
        this.colonistName = colonistName != null ? colonistName : "Colonist";
        this.jobId = jobId != null ? jobId : "unemployed";
        this.requestKey = requestKey != null ? requestKey : "supply.fabriccolonies.seeds";
        this.detail = detail != null ? detail : "";
        this.resolved = resolved;
    }

    public int getId() { return id; }
    public UUID getColonistUuid() { return colonistUuid; }
    public String getColonistName() { return colonistName; }
    public String getJobId() { return jobId; }
    public String getRequestKey() { return requestKey; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail != null ? detail : ""; }
    public boolean isResolved() { return resolved; }
    public void setResolved(boolean resolved) { this.resolved = resolved; }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putInt("Id", id);
        if (colonistUuid != null) nbt.putString("ColonistUuid", colonistUuid.toString());
        nbt.putString("ColonistName", colonistName);
        nbt.putString("JobId", jobId);
        nbt.putString("RequestKey", requestKey);
        if (!detail.isEmpty()) nbt.putString("Detail", detail);
        nbt.putBoolean("Resolved", resolved);
        return nbt;
    }

    public static ColonyRequest fromNbt(CompoundTag nbt) {
        UUID u = HutRecord.parseUuidSafe(nbt.getStringOr("ColonistUuid", ""));
        return new ColonyRequest(
                nbt.getIntOr("Id", 0),
                u != null ? u : new UUID(0L, 0L),
                nbt.getStringOr("ColonistName", "Colonist"),
                nbt.getStringOr("JobId", "unemployed"),
                nbt.getStringOr("RequestKey", "supply.fabriccolonies.seeds"),
                nbt.getStringOr("Detail", ""),
                nbt.getBooleanOr("Resolved", false)
        );
    }
}
