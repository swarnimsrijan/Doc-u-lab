package com.doculab.notification_service.service;

/** Housekeeping of data that is only kept for a while. */
public interface RetentionService {

    /** Forgets handled event ids older than the retention; returns how many were removed. */
    int purgeProcessedEvents();
}
