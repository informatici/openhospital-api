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
package org.isf.shared.exceptions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.log;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.isf.OpenHospitalApiApplication;
import org.isf.exatype.dto.ExamTypeDTO;
import org.isf.exatype.model.ExamType;
import org.isf.exatype.service.ExamTypeIoOperationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The error responses of real requests, with the whole application and the test database: nothing internal must reach the body.
 */
@SpringBootTest(classes = OpenHospitalApiApplication.class)
@AutoConfigureMockMvc
class OHErrorResponsesTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ExamTypeIoOperationRepository examTypeRepository;

	@Autowired
	private ObjectMapper objectMapper;

	@AfterEach
	void cleanUp() {
		examTypeRepository.deleteById("ER");
	}

	@Test
	@WithMockUser(username = "admin", authorities = {"examtypes.read"})
	void unknownPath_shouldReturnNotFoundWithGenericBody() throws Exception {
		mvc.perform(get("/examtypes-unknown/secret"))
			.andDo(log())
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value("Resource not found."))
			.andExpect(content().string(not(containsString("examtypes-unknown"))))
			.andExpect(content().string(not(containsString("Exception"))))
			.andExpect(content().string(not(containsString("stackTrace"))));
	}

	@Test
	@WithMockUser(username = "admin", authorities = {"examtypes.create"})
	void duplicateCode_shouldReturnUserFacingMessage() throws Exception {
		examTypeRepository.saveAndFlush(new ExamType("ER", "Error masking type"));

		// the message is the one of the core: the tests have no message bundle, so it comes as its key
		mvc.perform(post("/examtypes").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(new ExamTypeDTO("ER", "Same code"))))
			.andDo(log())
			.andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.message").value("angal.common.thecodeisalreadyinuse.msg"))
			.andExpect(content().string(not(containsString("OH_EXAMTYPE"))))
			.andExpect(content().string(not(containsString("Exception"))))
			.andExpect(content().string(not(containsString("stackTrace"))));
	}
}
