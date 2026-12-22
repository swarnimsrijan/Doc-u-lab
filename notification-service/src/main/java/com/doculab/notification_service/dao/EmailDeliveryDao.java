package com.doculab.notification_service.dao;

import com.doculab.notification_service.model.EmailDelivery;

import java.time.Instant;
import java.util.List;

public interface EmailDeliveryDao {

    void save(EmailDelivery delivery);

    /** Due pending deliveries, locked until the transaction ends. */
    List<EmailDelivery> lockDue(Instant now, int limit);
}
