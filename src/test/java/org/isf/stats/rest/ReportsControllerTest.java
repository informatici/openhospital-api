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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.log;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.MissingResourceException;

import org.isf.shared.exceptions.OHResponseEntityExceptionHandler;
import org.isf.stat.dto.JasperReportResultDto;
import org.isf.stat.dto.ReportLauncherDto;
import org.isf.stat.manager.JasperReportsManager;
import org.isf.stats.mapper.ReportLauncherMapper;
import org.isf.utils.exception.OHDataValidationException;
import org.isf.utils.exception.OHReportException;
import org.isf.utils.exception.model.OHExceptionMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.modelmapper.ModelMapper;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ReportsControllerTest {

	private static final String REQUEST = "/reports/statistics";

	private static final String PERIOD_REPORT = """
					{
					  "folder": "rpt_extra",
					  "fileName": "hmis108_cover",
					  "title": "HMIS 108 - Inpatient Monthly Report",
					  "userInputParameters": ["fromdate", "todate"],
					  "inputValues": { "dateFrom": "2026-01-01", "dateTo": "2026-01-31" }
					}
					""";

	private static final String MONTHLY_REPORT = """
					{
					  "folder": "rpt_extra",
					  "fileName": "hmis108_adm_by_diagnosisOut",
					  "inputValues": { "month": 10, "year": 2026 }
					}
					""";

	@Mock
	protected JasperReportsManager reportsManagerMock;

	protected ReportLauncherMapper reportLauncherMapper = new ReportLauncherMapper();

	private MockMvc mockMvc;

	private AutoCloseable closeable;

	@TempDir
	Path tempDir;

	@BeforeEach
	void setup() {
		closeable = MockitoAnnotations.openMocks(this);
		this.mockMvc = MockMvcBuilders
			.standaloneSetup(new ReportsController(reportsManagerMock, reportLauncherMapper))
			.setControllerAdvice(new OHResponseEntityExceptionHandler())
			.build();
		ReflectionTestUtils.setField(reportLauncherMapper, "modelMapper", new ModelMapper());
	}

	@AfterEach
	void closeService() throws Exception {
		closeable.close();
	}

	@Test
	void testGetReportsList_200() throws Exception {
		String request = "/reports";

		ReportLauncherDto report = new ReportLauncherDto("rpt_stat", "POI_ByAgeBySex", "Patients by age and sex", List.of("month", "year"));
		when(reportsManagerMock.getReportsList(null)).thenReturn(List.of(report));

		this.mockMvc
			.perform(get(request))
			.andDo(log())
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].folder").value("rpt_stat"))
			.andExpect(jsonPath("$[0].fileName").value("POI_ByAgeBySex"))
			.andExpect(jsonPath("$[0].title").value("Patients by age and sex"))
			.andExpect(jsonPath("$[0].userInputParameters[0]").value("month"))
			.andExpect(jsonPath("$[0].userInputParameters[1]").value("year"));

		verify(reportsManagerMock).getReportsList(null);
	}

	@Test
	void testGetReportsList_withLang_200() throws Exception {
		when(reportsManagerMock.getReportsList("it")).thenReturn(List.of());

		this.mockMvc
			.perform(get("/reports").param("lang", "it"))
			.andDo(log())
			.andExpect(status().isOk());

		verify(reportsManagerMock).getReportsList("it");
	}

	@Test
	void testGetReportsList_emptyList_200() throws Exception {
		String request = "/reports";

		when(reportsManagerMock.getReportsList()).thenReturn(List.of());

		this.mockMvc
			.perform(get(request))
			.andDo(log())
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("[]")));
	}

	@Test
	void testLaunchStatisticReport_pdf_200() throws Exception {
		Path pdf = Files.writeString(tempDir.resolve("hmis108_cover.pdf"), "%PDF-1.4");
		when(reportsManagerMock.getReport("rpt_extra", "hmis108_cover", null)).thenReturn(launchableReport("hmis108_cover", "fromdate", "todate"));
		when(reportsManagerMock.getReportPdf(any(ReportLauncherDto.class), eq(null))).thenReturn(new JasperReportResultDto(null, "hmis108_cover.jasper", pdf.toString()));

		this.mockMvc
			.perform(post(REQUEST).contentType(MediaType.APPLICATION_JSON).content(PERIOD_REPORT))
			.andDo(log())
			.andExpect(status().isOk())
			.andExpect(content().contentType(MediaType.APPLICATION_PDF))
			.andExpect(header().string("Content-Disposition", containsString("hmis108_cover.pdf")))
			.andExpect(content().bytes("%PDF-1.4".getBytes()));

		// the values filled in by the user reach the manager
		ArgumentCaptor<ReportLauncherDto> launched = ArgumentCaptor.forClass(ReportLauncherDto.class);
		verify(reportsManagerMock).getReportPdf(launched.capture(), eq(null));
		assertThat(launched.getValue().getFolder()).isEqualTo("rpt_extra");
		assertThat(launched.getValue().getFileName()).isEqualTo("hmis108_cover");
		assertThat(launched.getValue().getInputValues().getDateFrom()).isEqualTo(LocalDate.of(2026, 1, 1));
		assertThat(launched.getValue().getInputValues().getDateTo()).isEqualTo(LocalDate.of(2026, 1, 31));
	}

	@Test
	void testLaunchStatisticReport_excel_200() throws Exception {
		when(reportsManagerMock.getReport("rpt_extra", "hmis108_adm_by_diagnosisOut", null))
			.thenReturn(launchableReport("hmis108_adm_by_diagnosisOut", "year", "month"));
		doAnswer(invocation -> Files.writeString(Path.of(invocation.<String>getArgument(1)), "excel content"))
			.when(reportsManagerMock).getReportExcel(any(ReportLauncherDto.class), anyString(), eq(null));

		this.mockMvc
			.perform(post(REQUEST).param("format", "xlsx").contentType(MediaType.APPLICATION_JSON).content(MONTHLY_REPORT))
			.andDo(log())
			.andExpect(status().isOk())
			.andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
			.andExpect(header().string("Content-Disposition", containsString("hmis108_adm_by_diagnosisOut.xlsx")))
			.andExpect(content().bytes("excel content".getBytes()));

		ArgumentCaptor<ReportLauncherDto> launched = ArgumentCaptor.forClass(ReportLauncherDto.class);
		ArgumentCaptor<String> exportFile = ArgumentCaptor.forClass(String.class);
		verify(reportsManagerMock).getReportExcel(launched.capture(), exportFile.capture(), eq(null));
		assertThat(launched.getValue().getInputValues().getMonth()).isEqualTo(10);
		assertThat(launched.getValue().getInputValues().getYear()).isEqualTo(2026);
		// the temporary Excel file is removed once sent
		assertThat(Path.of(exportFile.getValue())).doesNotExist();
	}

	@Test
	void testLaunchStatisticReport_unknownReport_404() throws Exception {
		when(reportsManagerMock.getReport("rpt_extra", "hmis108_cover", null)).thenReturn(null);

		this.mockMvc
			.perform(post(REQUEST).contentType(MediaType.APPLICATION_JSON).content(PERIOD_REPORT))
			.andDo(log())
			.andExpect(status().isNotFound());

		verify(reportsManagerMock, never()).getReportPdf(any(ReportLauncherDto.class), any());
	}

	@Test
	void testLaunchStatisticReport_unsupportedFormat_400() throws Exception {
		this.mockMvc
			.perform(post(REQUEST).param("format", "docx").contentType(MediaType.APPLICATION_JSON).content(PERIOD_REPORT))
			.andDo(log())
			.andExpect(status().isBadRequest());

		verify(reportsManagerMock, never()).getReport(anyString(), anyString(), any());
	}

	@Test
	void testLaunchStatisticReport_invalidValues_400() throws Exception {
		when(reportsManagerMock.getReport("rpt_extra", "hmis108_cover", null)).thenReturn(launchableReport("hmis108_cover", "fromdate", "todate"));
		when(reportsManagerMock.getReportPdf(any(ReportLauncherDto.class), eq(null)))
			.thenThrow(new OHDataValidationException(new OHExceptionMessage("Date From cannot be after Date To.")));

		this.mockMvc
			.perform(post(REQUEST).contentType(MediaType.APPLICATION_JSON).content(PERIOD_REPORT))
			.andDo(log())
			.andExpect(status().isBadRequest())
			.andExpect(content().string(containsString("Date From cannot be after Date To.")));

		verify(reportsManagerMock).getReport(eq("rpt_extra"), eq("hmis108_cover"), eq(null));
	}


	@Test
	void testLaunchStatisticReport_withLang_200() throws Exception {
		Path pdf = Files.writeString(tempDir.resolve("hmis108_cover.pdf"), "%PDF-1.4");
		when(reportsManagerMock.getReport("rpt_extra", "hmis108_cover", "fr")).thenReturn(launchableReport("hmis108_cover", "fromdate", "todate"));
		when(reportsManagerMock.getReportPdf(any(ReportLauncherDto.class), eq("fr"))).thenReturn(new JasperReportResultDto(null, "hmis108_cover.jasper", pdf.toString()));

		this.mockMvc
			.perform(post(REQUEST).param("lang", "fr").contentType(MediaType.APPLICATION_JSON).content(PERIOD_REPORT))
			.andDo(log())
			.andExpect(status().isOk());

		verify(reportsManagerMock).getReport(eq("rpt_extra"), eq("hmis108_cover"), eq("fr"));
		verify(reportsManagerMock).getReportPdf(any(ReportLauncherDto.class), eq("fr"));
	}

	@Test
	void testPrintExamsListPdf_withLang_200() throws Exception {
		Path pdf = Files.writeString(tempDir.resolve("examslist.pdf"), "%PDF-1.4");
		when(reportsManagerMock.getExamsListPdf("it")).thenReturn(new JasperReportResultDto(null, "examslist.jasper", pdf.toString()));

		this.mockMvc
			.perform(get("/reports/exams-list").param("lang", "it").accept(MediaType.APPLICATION_PDF))
			.andDo(log())
			.andExpect(status().isOk())
			.andExpect(content().contentType(MediaType.APPLICATION_PDF));

		verify(reportsManagerMock).getExamsListPdf("it");
	}

	@Test
	void testPrintDiseasesListPdf_withLang_200() throws Exception {
		Path pdf = Files.writeString(tempDir.resolve("diseaseslist.pdf"), "%PDF-1.4");
		when(reportsManagerMock.getDiseasesListPdf("it")).thenReturn(new JasperReportResultDto(null, "diseaseslist.jasper", pdf.toString()));

		this.mockMvc
			.perform(get("/reports/diseases-list").param("lang", "it").accept(MediaType.APPLICATION_PDF))
			.andDo(log())
			.andExpect(status().isOk())
			.andExpect(content().contentType(MediaType.APPLICATION_PDF));

		verify(reportsManagerMock).getDiseasesListPdf("it");
	}

	@Test
	void testPrintExamsListPdf_missingTemplate_404() throws Exception {
		when(reportsManagerMock.getExamsListPdf(any())).thenThrow(
			new OHReportException(new FileNotFoundException("missing.jasper"), new OHExceptionMessage("Report not found.")));

		this.mockMvc
			.perform(get("/reports/exams-list"))
			.andDo(log())
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
	}

	@Test
	void testPrintExamsListPdf_missingBundle_404() throws Exception {
		when(reportsManagerMock.getExamsListPdf(any())).thenThrow(
			new OHReportException(new MissingResourceException("missing bundle", "examlist", "key"), new OHExceptionMessage("Report not found.")));

		this.mockMvc
			.perform(get("/reports/exams-list"))
			.andDo(log())
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
	}

	@Test
	void testPrintExamsListPdf_otherCause_500() throws Exception {
		when(reportsManagerMock.getExamsListPdf(any())).thenThrow(
			new OHReportException(new RuntimeException("boom"), new OHExceptionMessage("Failed to generate the report.")));

		this.mockMvc
			.perform(get("/reports/exams-list"))
			.andDo(log())
			.andExpect(status().isInternalServerError())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
	}

	private static ReportLauncherDto launchableReport(String fileName, String... parameters) {
		return new ReportLauncherDto("rpt_extra", fileName, "Title", List.of(parameters));
	}
}
