package live.craftmeet.redis;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.redisson.config.EqualJitterDelay;
import org.redisson.config.SingleServerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class RedisConfig {

	@Bean(destroyMethod = "shutdown")
	public RedissonClient redissonClient(
			@Value("${app.redis.address}") String address,
			@Value("${app.redis.password:}") String password,
			@Value("${app.redis.database:0}") int database,
			@Value("${app.redis.connect-timeout-ms:3000}") int connectTimeout,
			@Value("${app.redis.timeout-ms:3000}") int timeout,
			@Value("${app.redis.connection-pool-size:32}") int poolSize,
			@Value("${app.redis.connection-minimum-idle-size:8}") int minIdle,
			@Value("${app.redis.retry-attempts:3}") int retryAttempts,
			@Value("${app.redis.retry-interval-ms:1500}") int retryInterval) {

		Config config = new Config();
		config.setCodec(new StringCodec());

		SingleServerConfig single = config.useSingleServer()
				.setAddress(address)
				.setDatabase(database)
				.setConnectTimeout(connectTimeout)
				.setTimeout(timeout)
				.setConnectionPoolSize(poolSize)
				.setConnectionMinimumIdleSize(minIdle)
				.setRetryAttempts(retryAttempts)
				.setRetryDelay(new EqualJitterDelay(Duration.ofMillis(retryInterval), Duration.ofMillis(1500)));

		return Redisson.create(config);
	}
}
