package org.isf.stats.dto;

import org.isf.shared.exceptions.OHAPIException;
import org.isf.utils.exception.model.OHExceptionMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.util.Locale;

public enum ReportFormat {

	PDF("pdf", MediaType.APPLICATION_PDF_VALUE),
	XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
	XLS("xls", "application/vnd.ms-excel");

	private final String extension;
	private final String mediaType;

	ReportFormat(String extension, String mediaType) {
		this.extension = extension;
		this.mediaType = mediaType;
	}

	public String getExtension() {
		return extension;
	}

	public String getMediaType() {
		return mediaType;
	}

	public static ReportFormat of(String format) throws OHAPIException {
		String normalized = format == null ? "" : format.toLowerCase(Locale.ROOT);

		for (ReportFormat reportFormat : values()) {
			if (reportFormat.extension.equals(normalized)) {
				return reportFormat;
			}
		}

		throw new OHAPIException(
			new OHExceptionMessage(
				"Unsupported format '" + format + "': use pdf, xlsx or xls."
			),
			HttpStatus.BAD_REQUEST
		);
	}
}
