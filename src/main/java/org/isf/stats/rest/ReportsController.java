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
package org.isf.stats.rest;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.poi.util.IOUtils;
import org.isf.shared.exceptions.OHAPIException;
import org.isf.stat.dto.JasperReportResultDto;
import org.isf.stat.dto.ReportLauncherDto;
import org.isf.stat.manager.JasperReportsManager;
import org.isf.stats.dto.ReportFormat;
import org.isf.stats.dto.ReportLauncherDTO;
import org.isf.stats.mapper.ReportLauncherMapper;
import org.isf.utils.exception.OHServiceException;
import org.isf.utils.exception.model.OHExceptionMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Reports")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
public class ReportsController {

	private static final Logger LOGGER = LoggerFactory.getLogger(ReportsController.class);

	private final JasperReportsManager reportsManager;

	private final ReportLauncherMapper reportLauncherMapper;

	public ReportsController(JasperReportsManager reportsManager, ReportLauncherMapper reportLauncherMapper) {
		this.reportsManager = reportsManager;
		this.reportLauncherMapper = reportLauncherMapper;
	}

	/**
	 * Returns the list of the stat reports the user can launch (formerly built in the GUI report launcher).
	 *
	 * @return the available reports
	 */
	@GetMapping("/reports")
	public List<ReportLauncherDTO> getReportsList(
		@Parameter(description = "Report language tag (defaults to server language)", example = "en") @RequestParam(name = "lang", required = false) String lang) {
		return reportLauncherMapper.map2DTOList(reportsManager.getReportsList(lang));
	}

	@GetMapping(value = "/reports/exams-list", produces = { MediaType.APPLICATION_PDF_VALUE, MediaType.APPLICATION_JSON_VALUE })
	@ApiResponse(
		responseCode = "200",
		description = "Report generated",
		content = {
			@Content(
				mediaType = MediaType.APPLICATION_PDF_VALUE,
				schema = @Schema(type = "string", format = "binary")
			)
		}
	)
	@ApiResponse(responseCode = "404", description = "Report template or resource bundle not found")
	public ResponseEntity<byte[]> printExamsListPdf(
		@Parameter(description = "Report language tag (defaults to server language)", example = "en") @RequestParam(name = "lang", required = false) String lang,
		HttpServletRequest request) throws OHServiceException, IOException {
		return getReport(reportsManager.getExamsListPdf(lang), request);
	}

	@GetMapping(value = "/reports/diseases-list", produces = { MediaType.APPLICATION_PDF_VALUE, MediaType.APPLICATION_JSON_VALUE })
	@ApiResponse(
		responseCode = "200",
		description = "Report generated",
		content = {
			@Content(
				mediaType = MediaType.APPLICATION_PDF_VALUE,
				schema = @Schema(type = "string", format = "binary")
			)
		}
	)
	@ApiResponse(responseCode = "404", description = "Report template or resource bundle not found")
	public ResponseEntity<byte[]> printDiseasesListPdf(
		@Parameter(description = "Report language tag (defaults to server language)", example = "en") @RequestParam(name = "lang", required = false) String lang,
		HttpServletRequest request) throws OHServiceException, IOException {
		return getReport(reportsManager.getDiseasesListPdf(lang), request);
	}

	private ResponseEntity<byte[]> getReport(
		JasperReportResultDto resultDto, HttpServletRequest request
	) throws OHServiceException, IOException {
		Path report = Paths.get(resultDto.getFilename()).normalize();
		Resource resource;
		try {
			resource = new UrlResource(report.toUri());
			if (!resource.exists()) {
				throw new OHAPIException(new OHExceptionMessage("File not found."));
			}
		} catch (MalformedURLException e) {
			throw new OHAPIException(new OHExceptionMessage("File not found."));
		}

		String contentType;
		try {
			contentType = request.getServletContext().getMimeType(resource.getFile().getAbsolutePath());
		} catch (IOException ex) {
			throw new OHAPIException(new OHExceptionMessage("Failed to load the file's type."));
		}

		// Fallback to the default content type if type could not be determined
		if (contentType == null) {
			contentType = "application/octet-stream";
		}

		byte[] out = IOUtils.toByteArray(resource.getInputStream());

		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(contentType))
			.header(HttpHeaders.CONTENT_DISPOSITION,
				"attachment; filename=\"" + resource.getFilename() + '"')
			.body(out);
	}

	/**
	 * Generates a stat report and returns it as a file to download.
	 *
	 * @param reportDTO the report to launch, as listed by {@code GET /reports}, with the values filled in by the user in {@code inputValues}
	 * @param format the format of the file: {@code pdf}, {@code xlsx} or {@code xls}
	 * @return the generated file
	 * @throws OHServiceException if the report is unknown, a value is missing or invalid, or the generation fails
	 */
	@PostMapping(value = "/reports/statistics", consumes = MediaType.APPLICATION_JSON_VALUE,
		produces = { MediaType.APPLICATION_PDF_VALUE, ReportFormat.XLSX_MEDIA_TYPE, ReportFormat.XLS_MEDIA_TYPE, MediaType.APPLICATION_JSON_VALUE })
	@Operation(summary = "Launch a stat report",
		description = "Reports expecting fromdate/todate need inputValues.dateFrom and inputValues.dateTo (yyyy-MM-dd), "
			+ "reports expecting month/year need inputValues.month (1-12) and inputValues.year.")
	@ApiResponse(
		responseCode = "200",
		description = "Report generated",
		content = {
			@Content(
				mediaType = MediaType.APPLICATION_PDF_VALUE,
				schema = @Schema(type = "string", format = "binary")
			),
			@Content(
				mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				schema = @Schema(type = "string", format = "binary")
			),
			@Content(
				mediaType = "application/vnd.ms-excel",
				schema = @Schema(type = "string", format = "binary")
			)
		}
	)
	public ResponseEntity<byte[]> launchStatisticReport(
		@RequestBody ReportLauncherDTO reportDTO,
		@Parameter(description = "pdf (default), xlsx or xls") @RequestParam(name = "format", defaultValue = "pdf") String format,
		@Parameter(description = "Report language tag (defaults to server language)", example = "en") @RequestParam(name = "lang", required = false) String lang)
		throws OHServiceException {
		ReportFormat reportFormat = ReportFormat.of(format);
		ReportLauncherDto report = reportLauncherMapper.map2Model(reportDTO);
		if (reportsManager.getReport(report.getFolder(), report.getFileName(), lang) == null) {
			throw new OHAPIException(new OHExceptionMessage("Report not found."), HttpStatus.NOT_FOUND);
		}

		String downloadName = report.getFileName() + '.' + reportFormat.getExtension();
		if (reportFormat == ReportFormat.PDF) {
			JasperReportResultDto result = reportsManager.getReportPdf(report, lang);
			return file(readFile(Path.of(result.getFilename())), reportFormat, downloadName);
		}

		Path exportFile = null;
		try {
			exportFile = Files.createTempFile("oh-statistics-", '.' + reportFormat.getExtension());
			reportsManager.getReportExcel(report, exportFile.toString(), lang);
			return file(readFile(exportFile), reportFormat, downloadName);
		} catch (IOException e) {
			LOGGER.error("Unable to create the Excel file of report {}", report.getFileName(), e);
			throw new OHAPIException(new OHExceptionMessage("Failed to generate the report."), HttpStatus.INTERNAL_SERVER_ERROR);
		} finally {
			deleteQuietly(exportFile);
		}
	}

	private static byte[] readFile(Path file) throws OHAPIException {
		try {
			return Files.readAllBytes(file);
		} catch (IOException e) {
			LOGGER.error("Unable to read the generated report {}", file, e);
			throw new OHAPIException(new OHExceptionMessage("Failed to generate the report."), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	private static ResponseEntity<byte[]> file(byte[] content, ReportFormat format, String filename) {
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(format.getMediaType()))
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
			.contentLength(content.length)
			.body(content);
	}

	private static void deleteQuietly(Path file) {
		if (file == null) {
			return;
		}
		try {
			Files.deleteIfExists(file);
		} catch (IOException e) {
			LOGGER.warn("Unable to delete the temporary file {}", file);
		}
	}
}
