/*
 * Open Hospital (www.open-hospital.org)
 * Copyright © 2006-2026 Informatici Senza Frontiere (info@informaticisenzafrontiere.org)
 *
 * Open Hospital is a free and open source software for healthcare data management.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * https://www.gnu.org/licenses/gpl-3.0-standalone.html
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.isf.stats.dto;

import java.util.Locale;

import org.isf.shared.exceptions.OHAPIException;
import org.isf.utils.exception.model.OHExceptionMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

public enum ReportFormat {

	PDF("pdf", MediaType.APPLICATION_PDF_VALUE),
	XLSX("xlsx", MediaTypes.XLSX),
	XLS("xls", MediaTypes.XLS);

	public static final String XLSX_MEDIA_TYPE = MediaTypes.XLSX;
	public static final String XLS_MEDIA_TYPE = MediaTypes.XLS;

	private static final class MediaTypes {
		static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
		static final String XLS = "application/vnd.ms-excel";
	}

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
