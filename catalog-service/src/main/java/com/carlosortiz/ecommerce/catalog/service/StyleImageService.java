package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.catalog.exception.ImageNotFoundException;
import com.carlosortiz.ecommerce.catalog.exception.InvalidImageException;
import com.carlosortiz.ecommerce.catalog.exception.StyleNotFoundException;
import com.carlosortiz.ecommerce.catalog.model.StyleImage;
import com.carlosortiz.ecommerce.catalog.model.StyleResponse;
import com.carlosortiz.ecommerce.catalog.repository.StyleImageRepository;
import com.carlosortiz.ecommerce.catalog.repository.StyleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class StyleImageService {

	public static final int MAX_BYTES = 2 * 1024 * 1024;

	private static final byte[] JPEG = HexFormat.of().parseHex("ffd8ff");

	private static final byte[] PNG = HexFormat.of().parseHex("89504e470d0a1a0a");

	private final StyleRepository styles;

	private final StyleImageRepository images;

	public StyleImageService(StyleRepository styles, StyleImageRepository images) {
		this.styles = styles;
		this.images = images;
	}

	public StyleImage get(UUID styleId, UUID imageId) {
		return images.findByIdAndStyleId(imageId, styleId).orElseThrow(() -> new ImageNotFoundException(imageId));
	}

	@Transactional
	public StyleResponse replace(UUID styleId, byte[] content) {
		String contentType = typeOf(content);
		requireStyle(styleId);
		images.deleteByStyleId(styleId);
		images.saveAndFlush(new StyleImage(styleId, contentType, content));
		return read(styleId);
	}

	@Transactional
	public StyleResponse remove(UUID styleId) {
		requireStyle(styleId);
		images.deleteByStyleId(styleId);
		return read(styleId);
	}

	// Load the style only after the image changed: its image ID is read together with it
	private StyleResponse read(UUID styleId) {
		return styles.findById(styleId).map(StyleResponse::from).orElseThrow(() -> new StyleNotFoundException(styleId));
	}

	private void requireStyle(UUID styleId) {
		if (!styles.existsById(styleId)) {
			throw new StyleNotFoundException(styleId);
		}
	}

	// Decide the type from the content, never from the request: browsers are told to trust it
	private static String typeOf(byte[] content) {
		if (content.length > MAX_BYTES) {
			throw new InvalidImageException(HttpStatus.CONTENT_TOO_LARGE, "The image must be 2 MB or smaller");
		}
		if (startsWith(content, JPEG)) {
			return MediaType.IMAGE_JPEG_VALUE;
		}
		if (startsWith(content, PNG)) {
			return MediaType.IMAGE_PNG_VALUE;
		}
		throw new InvalidImageException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "The image must be a JPEG or PNG file");
	}

	private static boolean startsWith(byte[] content, byte[] signature) {
		return content.length > signature.length
				&& Arrays.equals(content, 0, signature.length, signature, 0, signature.length);
	}

}
