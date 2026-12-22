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
package org.isf.patient.rest;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.isf.OpenHospitalApiApplication;
import org.isf.patient.manager.PatientBrowserManager;
import org.isf.patient.model.Patient;
import org.isf.patient.model.PatientNote;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = OpenHospitalApiApplication.class)
@AutoConfigureMockMvc
class PatientControllerSecurityTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private PatientBrowserManager patientBrowserManager;

	@Test
	@WithMockUser(username = "admin", authorities = {"patients.read", "patients.update", "patients.delete"})
	void anonymizePatient_shouldReturnForbidden_whenUserLacksAnonymizeAuthority() throws Exception {
		mvc.perform(delete("/patients/{code}/personal-data", 123)).andExpect(status().isForbidden());

		verify(patientBrowserManager, never()).anonymizePatient(anyInt());
	}

	@Test
	@WithMockUser(username = "admin", authorities = {"patient.anonymize"})
	void anonymizePatient_shouldReturnOk_whenUserHasAnonymizeAuthority() throws Exception {
		Patient patient = new Patient();
		when(patientBrowserManager.getPatientById(123)).thenReturn(patient);
		when(patientBrowserManager.anonymizePatient(123)).thenReturn(patient);

		mvc.perform(delete("/patients/{code}/personal-data", 123)).andExpect(status().isOk());

		verify(patientBrowserManager).anonymizePatient(123);
	}

	@Test
	@WithMockUser(username = "admin", authorities = {"patients.read"})
	void getPatientNotes_shouldReturnForbidden_whenUserLacksAnonymizeAuthority() throws Exception {
		mvc.perform(get("/patients/{code}/notes", 123)).andExpect(status().isForbidden());

		verify(patientBrowserManager, never()).getPatientNotes(anyInt());
	}

	@Test
	@WithMockUser(username = "admin", authorities = {"patient.anonymize"})
	void getPatientNotes_shouldReturnOk_whenUserHasAnonymizeAuthority() throws Exception {
		when(patientBrowserManager.getPatientNotes(123)).thenReturn(List.of(new PatientNote(PatientNote.Source.ADMISSION, 7, null, "Call the son"),
			new PatientNote(PatientNote.Source.ANAMNESIS, 8, null, "Penicillin", PatientNote.Field.PAT_ALLERGY)));

		mvc.perform(get("/patients/{code}/notes", 123))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].source").value("ADMISSION"))
			.andExpect(jsonPath("$[0].recordId").value(7))
			.andExpect(jsonPath("$[0].text").value("Call the son"))
			.andExpect(jsonPath("$[0].field").doesNotExist())
			.andExpect(jsonPath("$[1].source").value("ANAMNESIS"))
			.andExpect(jsonPath("$[1].field").value("PAT_ALLERGY"));
	}
}
