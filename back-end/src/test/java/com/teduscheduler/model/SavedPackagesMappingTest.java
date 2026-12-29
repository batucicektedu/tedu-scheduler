package com.teduscheduler.model;

import com.teduscheduler.repository.SavedPackagesRepository;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy;
import org.springframework.boot.orm.jpa.hibernate.SpringPhysicalNamingStrategy;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;

import static org.junit.Assert.assertEquals;

/** Eşleme ve liste sorguları veritabanısız denetlenir: hatalı sorgu uygulamanın açılmasını engeller. */
public class SavedPackagesMappingTest {

    @Test
    public void mappingAndSummaryQueriesAreValid() {
        StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQL10Dialect")
                .applySetting("hibernate.temp.use_jdbc_metadata_defaults", "false")
                .build();
        try (SessionFactory factory = new MetadataSources(registry)
                .addAnnotatedClass(SavedPackages.class)
                .getMetadataBuilder()
                .applyPhysicalNamingStrategy(new SpringPhysicalNamingStrategy())
                .applyImplicitNamingStrategy(new SpringImplicitNamingStrategy())
                .build().buildSessionFactory();
             Session session = factory.openSession()) {
            int queries = 0;
            for (Method method : SavedPackagesRepository.class.getDeclaredMethods()) {
                Query query = method.getAnnotation(Query.class);
                if (query == null) continue;
                session.createQuery(query.value());
                queries++;
            }
            assertEquals(2, queries);
        }
    }
}
