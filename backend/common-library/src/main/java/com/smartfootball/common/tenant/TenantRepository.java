package com.smartfootball.common.tenant;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

/** Hibernate 6 discriminator tenancy does not scope EntityManager.find; use a scoped query. */
@Transactional(readOnly = true)
public class TenantRepository<T, ID> extends SimpleJpaRepository<T, ID> {
    private final JpaEntityInformation<T, ?> information;
    private final EntityManager manager;
    public TenantRepository(JpaEntityInformation<T, ?> information, EntityManager manager) {
        super(information, manager); this.information = information; this.manager = manager;
    }
    @Override public Optional<T> findById(ID id) {
        if (id == null) throw new IllegalArgumentException("An identifier is required.");
        var builder = manager.getCriteriaBuilder();
        var criteria = builder.createQuery(information.getJavaType());
        var root = criteria.from(information.getJavaType());
        criteria.select(root).where(builder.equal(root.get(information.getRequiredIdAttribute().getName()), id));
        return manager.createQuery(criteria).getResultStream().findFirst();
    }
    @Override public boolean existsById(ID id) { return findById(id).isPresent(); }
    @Override public T getReferenceById(ID id) { return findById(id).orElseThrow(() -> new EntityNotFoundException("Record not found in this academy.")); }
    @Override public T getById(ID id) { return getReferenceById(id); }
    @Override public T getOne(ID id) { return getReferenceById(id); }
    @Override @Transactional public void deleteById(ID id) { findById(id).ifPresent(this::delete); }
}
