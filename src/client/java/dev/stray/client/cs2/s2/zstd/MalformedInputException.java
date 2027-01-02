package dev.stray.client.cs2.s2.zstd;

public class MalformedInputException extends RuntimeException {
	public MalformedInputException(long offset, String reason) {
		super(reason + ": offset=" + offset);
	}
}
