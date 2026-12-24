package cn.pixelstudio;

public record AuditEvent(String actor,String action,long animationId) {}
