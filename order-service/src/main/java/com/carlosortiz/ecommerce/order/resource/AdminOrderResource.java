package com.carlosortiz.ecommerce.order.resource;

import com.carlosortiz.ecommerce.order.model.AdminOrderResponse;
import com.carlosortiz.ecommerce.order.model.OrderStatus;
import com.carlosortiz.ecommerce.order.service.OrderService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Endpoints that show other customers' orders belong here: SecurityConfig lets only admins into /api/admin
@RestController
@RequestMapping(path = "/api/admin/orders", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminOrderResource {

	private final OrderService service;

	public AdminOrderResource(OrderService service) {
		this.service = service;
	}

	@GetMapping
	public PagedModel<AdminOrderResponse> list(@RequestParam(required = false) OrderStatus status,
			@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return new PagedModel<>(service.listEveryones(status, page, size));
	}

}
