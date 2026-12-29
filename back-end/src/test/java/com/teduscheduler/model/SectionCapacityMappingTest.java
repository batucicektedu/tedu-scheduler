package com.teduscheduler.model;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy;
import org.springframework.boot.orm.jpa.hibernate.SpringPhysicalNamingStrategy;

import static org.junit.Assert.assertEquals;

/** Tablo eşlemesi veritabanısız kurulur: yanlış sütun adı uygulamanın açılmasını engeller. */
public class SectionCapacityMappingTest {

    @Test
    public void mappingBuildsWithSpringNaming() {
        StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQL10Dialect")
                .applySetting("hibernate.temp.use_jdbc_metadata_defaults", "false")
                .build();
        Metadata metadata = new MetadataSources(registry)
                .addAnnotatedClass(SectionCapacity.class)
                .getMetadataBuilder()
                .applyPhysicalNamingStrategy(new SpringPhysicalNamingStrategy())
                .applyImplicitNamingStrategy(new SpringImplicitNamingStrategy())
                .build();
        assertEquals("section_capacity",
                metadata.getEntityBinding(SectionCapacity.class.getName()).getTable().getName());
        StandardServiceRegistryBuilder.destroy(registry);
    }
}
