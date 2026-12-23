package it.mypersonalchef.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Enables @CreatedDate / @LastModifiedDate. Indexes declared with @Indexed / @CompoundIndex are created
 * at startup in every profile because spring.data.mongodb.auto-index-creation=true is set in the base
 * application.yml (not only in dev/test).
 */
@Configuration
@EnableMongoAuditing
public class MongoConfig {
}
