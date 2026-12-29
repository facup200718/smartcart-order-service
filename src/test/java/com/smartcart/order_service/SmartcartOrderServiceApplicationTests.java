package com.smartcart.order_service;

import com.smartcart.order_service.repository.OrderRepository;
import com.smartcart.order_service.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
		"spring.autoconfigure.exclude="
				+ "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
				+ "org.springframework.boot.jpa.autoconfigure.JpaRepositoriesAutoConfiguration,"
				+ "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
				+ "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration"
})
class SmartcartOrderServiceApplicationTests {

	@MockitoBean
	private OrderRepository orderRepository;

	@MockitoBean
	private OutboxEventRepository outboxEventRepository;

	@Test
	void contextLoads() {
	}

}
