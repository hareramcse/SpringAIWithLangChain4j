package com.hs.spring_ai_adviser.exception;

public class BlockedContentException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public BlockedContentException(String message) {
		super(message);
	}

}