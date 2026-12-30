package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.model.StyleImage;
import com.carlosortiz.ecommerce.catalog.model.StyleResponse;
import com.carlosortiz.ecommerce.catalog.service.StyleImageService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/styles/{styleId}")
public class StyleImageResource {

	private final StyleImageService service;

	public StyleImageResource(StyleImageService service) {
		this.service = service;
	}

	@GetMapping("/images/{imageId}")
	public ResponseEntity<byte[]> get(@PathVariable UUID styleId, @PathVariable UUID imageId) {
		StyleImage image = service.get(styleId, imageId);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(image.getContentType()))
				.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
				.body(image.getContent());
	}

	// Never read the whole body first: it can be larger than the memory
	@PutMapping(path = "/image", consumes = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE},
			produces = MediaType.APPLICATION_JSON_VALUE)
	public StyleResponse replace(@PathVariable UUID styleId, InputStream content) throws IOException {
		return service.replace(styleId, content.readNBytes(StyleImageService.MAX_BYTES + 1));
	}

	@DeleteMapping(path = "/image", produces = MediaType.APPLICATION_JSON_VALUE)
	public StyleResponse remove(@PathVariable UUID styleId) {
		return service.remove(styleId);
	}

}
