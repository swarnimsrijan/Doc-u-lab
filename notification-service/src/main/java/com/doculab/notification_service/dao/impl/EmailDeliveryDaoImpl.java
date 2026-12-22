package com.doculab.notification_service.dao.impl;

import com.doculab.notification_service.dao.EmailDeliveryDao;
import com.doculab.notification_service.model.EmailDelivery;
import com.doculab.notification_service.repository.EmailDeliveryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class EmailDeliveryDaoImpl implements EmailDeliveryDao {

    private final EmailDeliveryRepository repository;

    @Override
    public void save(EmailDelivery delivery) {
        repository.save(delivery);
    }

    @Override
    public List<EmailDelivery> lockDue(Instant now, int limit) {
        return repository.lockDue(now, limit);
    }
}
