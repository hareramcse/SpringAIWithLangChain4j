package com.hs.conditionalworkflow.domain;

public enum ContentFlag {
	APPROVED("approved"),
	REVIEW("review"),
	REJECTED("rejected");

	private final String wireValue;

	ContentFlag(String wireValue) {
		this.wireValue = wireValue;
	}

	public String wireValue() {
		return wireValue;
	}

	public static ContentFlag fromWire(String value) {
		if (value == null) {
			return REJECTED;
		}
		for (ContentFlag flag : values()) {
			if (flag.wireValue.equalsIgnoreCase(value)) {
				return flag;
			}
		}
		return REJECTED;
	}
}