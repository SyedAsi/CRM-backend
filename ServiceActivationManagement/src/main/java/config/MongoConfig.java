package config;


import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.ReadPreference;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import io.micrometer.core.instrument.MeterRegistry;
import org.bson.BsonType;
import org.bson.UuidRepresentation;
import org.bson.codecs.BsonTypeClassMap;
import org.bson.codecs.Codec;
import org.bson.codecs.configuration.CodecRegistries;
import org.bson.codecs.configuration.CodecRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.config.AbstractMongoClientConfiguration;
import org.springframework.data.mongodb.core.convert.DbRefResolver;
import org.springframework.data.mongodb.core.convert.DefaultDbRefResolver;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

@Configuration
public class MongoConfig extends AbstractMongoClientConfiguration {

    @Value("${spring.data.mongodb.host:localhost}")
    private String dbHost;

    @Value("${spring.data.mongodb.port:27017}")
    private int dbPort;

    @Value("${spring.data.mongodb.database:bulk-orders}")
    private String dbName;

    @Value("${spring.data.mongodb.username:#{null}}")
    private String dbUsername;

    @Value("${spring.data.mongodb.password:#{null}}")
    private String dbPassword;

    @Value("${spring.data.mongodb.tlsFlag:true}")
    private Boolean tlsFlag;


    private final MeterRegistry registry;

    public MongoConfig( MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * Helper method to determine the Mongo connection String. When deployed to AWS via Terraform scripts then the
     * configuration values dbUri, dbUsername, and dbPassword are injected as environment variables. Thus services are
     * configured to use the correct DocumentDB cluster/instance via the associated task definitions within Terraform.
     *
     * @return ConnectionString - the mongo connection string
     */

    private ConnectionString getConnectionString() {
        String connectionString;
        connectionString = "mongodb://%s:%s/%s?tls=%s&retryWrites=false".formatted( dbHost, dbPort, dbName, tlsFlag);
        return new ConnectionString(connectionString);
    }

    @Override
    protected String getDatabaseName() {
        return dbName;
    }

    /**
     * Constructs a MongoClient instance based upon configuration settings. On AWS TLS is required and thus an SslContext
     * with a trust store containing AWS related certificates is required
     *
     * @return MongoClient - the configured mongo client that will be wrapped by Spring MongoTemplate
     */

    @Override
    public MongoClient mongoClient() {

        CodecRegistry defaultCodecRegistry = MongoClientSettings.getDefaultCodecRegistry();


        EnumMap<BsonType, Class<?>> replacements = new EnumMap<> (BsonType.class);

        replacements.put(BsonType.DATE_TIME, OffsetDateTime.class);
        BsonTypeClassMap bsonTypeClassMap = new BsonTypeClassMap(replacements);
        DocumentCodecProvider documentCodecProvider = new DocumentCodecProvider(bsonTypeClassMap);


        Codec<OffsetDateTime> offsetDateTimeCodec = new OffsetDateTimeCodec();

        CodecRegistry codecRegistry = CodecRegistries.
                fromRegistries(CodecRegistries.fromCodecs(offsetDateTimeCodec),
                        CodecRegistries.fromProviders(documentCodecProvider),defaultCodecRegistry);


        final MongoClientSettings builder = MongoClientSettings.builder()
                .applyConnectionString(getConnectionString())
                .addCommandListener(new CollectionAwareMongoMetricsCommandListener(registry))
                .applyToSslSettings(bld -> bld.context(AWSSecurityContextUtil.createAwsContext()))
                .uuidRepresentation(UuidRepresentation.STANDARD)
                .readPreference(ReadPreference.secondaryPreferred())
                .codecRegistry(codecRegistry)
                .build();

        return MongoClients.create(builder);
    }

    @Bean
    @Override
    public MappingMongoConverter mappingMongoConverter(MongoDatabaseFactory databaseFactory,
                                                       MongoCustomConversions customConversions, MongoMappingContext mappingContext) {

        DbRefResolver dbRefResolver = new DefaultDbRefResolver(databaseFactory);
        MappingMongoConverter converter = new MappingMongoConverter(dbRefResolver, mappingContext);

        List<Converter<?,?>> converterList = new ArrayList<>();
        converterList.add(new MongoLocalDateTimeFromStringConverter());

        converter.setCustomConversions(new MongoCustomConversions(converterList));
        converter.setCodecRegistryProvider(databaseFactory);

        return converter;
    }

    private static final class MongoLocalDateTimeFromStringConverter implements Converter<String, OffsetDateTime> {
        @Override
        public OffsetDateTime convert(String source) {
            return source == null ? null : OffsetDateTime.parse(source);
        }

    }
    @Override
    protected boolean autoIndexCreation() {
        return true;
    }
}

