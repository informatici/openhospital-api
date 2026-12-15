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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.isf.admission.manager.AdmissionBrowserManager;
import org.isf.admission.model.Admission;
import org.isf.patadminissue.manager.PatientAdminIssueBrowserManager;
import org.isf.patadminissue.mapper.PatientAdminIssueMapper;
import org.isf.patadminissue.model.PatientAdminIssue;
import org.isf.patconsensus.manager.PatientConsensusBrowserManager;
import org.isf.patconsensus.model.PatientConsensus;
import org.isf.patient.dto.PatientDTO;
import org.isf.patient.dto.PatientNoteDTO;
import org.isf.patient.manager.PatientBrowserManager;
import org.isf.patient.mapper.PatientMapper;
import org.isf.patient.model.Patient;
import org.isf.shared.exceptions.OHAPIException;
import org.isf.shared.pagination.Page;
import org.isf.utils.exception.OHDataValidationException;
import org.isf.utils.exception.OHServiceException;
import org.isf.utils.exception.model.OHExceptionMessage;
import org.isf.utils.pagination.PagedResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Patients")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
public class PatientController {

	private static final Logger LOGGER = LoggerFactory.getLogger(PatientController.class);

	// TODO: to centralize
	protected static final String DEFAULT_PAGE_SIZE = "80";

	private final PatientBrowserManager patientManager;

	private final AdmissionBrowserManager admissionManager;

	private final PatientConsensusBrowserManager patientConsensusManager;

	private final PatientAdminIssueBrowserManager patientAdminIssueManager;

	private final PatientMapper patientMapper;

	private final PatientAdminIssueMapper patientAdminIssueMapper;

	public PatientController(
		PatientBrowserManager patientManager,
		AdmissionBrowserManager admissionManager,
		PatientMapper patientMapper,
		PatientConsensusBrowserManager patientConsensusManager,
		PatientAdminIssueBrowserManager patientAdminIssueManager,
		PatientAdminIssueMapper patientAdminIssueMapper
	) {
		this.patientManager = patientManager;
		this.admissionManager = admissionManager;
		this.patientMapper = patientMapper;
		this.patientConsensusManager = patientConsensusManager;
		this.patientAdminIssueManager = patientAdminIssueManager;
		this.patientAdminIssueMapper = patientAdminIssueMapper;
	}

	/**
	 * Create new {@link Patient}.
	 *
	 * @param newPatient Patient payload
	 * @return The created patient
	 * @throws OHServiceException When failed to create patient
	 */
	@PostMapping(value = "/patients")
	@ResponseStatus(HttpStatus.CREATED)
	public PatientDTO newPatient(@RequestBody PatientDTO newPatient) throws OHServiceException {
		String name = StringUtils.hasLength(newPatient.getName()) ? newPatient.getFirstName() + ' ' + newPatient.getSecondName() : newPatient.getName();
		LOGGER.info("Create patient '{}'.", name);

		// TODO: remove this line when UI will be ready to collect the patient consensus
		newPatient.setConsensusFlag(true);
		if (newPatient.getBlobPhoto() != null && newPatient.getBlobPhoto().length == 0) {
			throw new OHAPIException(new OHExceptionMessage("Malformed picture."));
		}
		Patient patientModel = patientMapper.map2Model(newPatient);
		Patient patient = patientManager.savePatient(patientModel);

		if (patient == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not created."));
		}

		PatientDTO createdPatient = patientMapper.map2DTO(patient);
		createdPatient.setAdministrativeIssues(List.of());
		return createdPatient;
	}

	@PutMapping(value = "/patients/{code}")
	public PatientDTO updatePatient(@PathVariable int code, @RequestBody PatientDTO updatePatient) throws OHServiceException {
		LOGGER.info("Update patient code: '{}'.", code);
		if (!updatePatient.getCode().equals(code)) {
			throw new OHAPIException(new OHExceptionMessage("Patient code mismatch."));
		}
		Patient patientRead = patientManager.getPatientById(code);
		if (patientRead == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not found."), HttpStatus.NOT_FOUND);
		}

		Optional<PatientConsensus> patientConsensus = patientConsensusManager.getPatientConsensusByUserId(patientRead.getCode());
		if (patientConsensus.isEmpty()) {
			throw new OHAPIException(new OHExceptionMessage("PatientConsensus not found."));
		}
		if (updatePatient.getBlobPhoto() != null && updatePatient.getBlobPhoto().length == 0) {
			throw new OHAPIException(new OHExceptionMessage("Malformed picture."));
		}
		Patient updatePatientModel = patientMapper.map2Model(updatePatient);
		updatePatientModel.getPatientConsensus().setPatient(updatePatientModel);
		updatePatientModel.getPatientConsensus().setId(patientConsensus.get().getId());
		updatePatientModel.setLock(patientRead.getLock());
		Patient patient = patientManager.savePatient(updatePatientModel);
		if (patient == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not updated."));
		}

		return withOpenAdministrativeIssues(patientMapper.map2DTO(patient));
	}

	@GetMapping(value = "/patients")
	public Page<PatientDTO> getPatients(
		@RequestParam(value = "page", required = false, defaultValue = "0") int page,
		@RequestParam(value = "size", required = false, defaultValue = DEFAULT_PAGE_SIZE) int size
	) throws OHServiceException {
		LOGGER.info("Get patients page: {}  size: {}.", page, size);
		PagedResponse<Patient> patients = patientManager.getPatientsPageable(page, size);

		Page<PatientDTO> patientPageableDTO = new Page<>();
		List<PatientDTO> patientsDTO = withOpenAdministrativeIssues(patientMapper.map2DTOList(patients.getData()));
		patientPageableDTO.setData(patientsDTO);
		patientPageableDTO.setPageInfo(patientMapper.setParameterPageInfo(patients.getPageInfo()));

		return patientPageableDTO;
	}

	@GetMapping(value = "/patients/{code}")
	public PatientDTO getPatient(@PathVariable("code") int code) throws OHServiceException {
		LOGGER.info("Get patient code: '{}'.", code);
		Patient patient = patientManager.getPatientById(code);
		LOGGER.info("Patient retrieved: {}.", patient);
		if (patient == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not found."), HttpStatus.NOT_FOUND);
		}

		LOGGER.debug("AdmissionBrowserManager injected: {}.", admissionManager);
		Admission admission = admissionManager.getCurrentAdmission(patient);
		LOGGER.debug("Admission retrieved: {}.", admission);
		Boolean status = admission != null;

		return withOpenAdministrativeIssues(patientMapper.map2DTOWS(patient, status));
	}

	@GetMapping(value = "/patients/search/{identifier}")
	public List<PatientDTO> searchPatientByIdentifier(@PathVariable("identifier") String identifier) throws OHServiceException {
		LOGGER.info("Get patient with existing Code: '{}'.", identifier);
		List<Patient> patientList = patientManager.getPatientByIdentifier(identifier);

		return withOpenAdministrativeIssues(patientList.stream().map(patient -> {
			Admission admission = admissionManager.getCurrentAdmission(patient);
			Boolean status = admission != null;
			return patientMapper.map2DTOWS(patient, status);
		}).toList());
	}

	@GetMapping(value = "/patients/search/existing/{identifier}")
	public boolean isPatientIdentifierPresent(@PathVariable String identifier) throws OHServiceException {
		return patientManager.isPatientIdentifierPresent(identifier);
	}

	@GetMapping(value = "/patients/search")
	public List<PatientDTO> searchPatient(
		@RequestParam(value = "firstName", defaultValue = "", required = false) String firstName,
		@RequestParam(value = "secondName", defaultValue = "", required = false) String secondName,
		@RequestParam(value = "birthDate", defaultValue = "", required = false) LocalDateTime birthDate,
		@RequestParam(value = "address", defaultValue = "", required = false) String address
	) throws OHServiceException {
		Map<String, Object> params = new HashMap<>();

		if (firstName != null && !firstName.isEmpty()) {
			params.put("firstName", firstName);
		}

		if (secondName != null && !secondName.isEmpty()) {
			params.put("secondName", secondName);
		}

		if (birthDate != null) {
			params.put("birthDate", birthDate);
		}

		if (address != null && !address.isEmpty()) {
			params.put("address", address);
		}

		List<Patient> patientList = new ArrayList<>();
		if (!params.entrySet().isEmpty()) {
			patientList = patientManager.getPatients(params);
		}

		return withOpenAdministrativeIssues(patientList.stream().map(patient -> {
			Admission admission = admissionManager.getCurrentAdmission(patient);
			Boolean status = admission != null;
			return patientMapper.map2DTOWS(patient, status);
		}).toList());
	}

	@GetMapping(value = "/patients/all")
	public PatientDTO getPatientAll(@RequestParam int code) throws OHServiceException {
		LOGGER.info("Get patient for provided code even if logically deleted: '{}'.", code);
		Patient patient = patientManager.getPatientAll(code);
		if (patient == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not found."), HttpStatus.NOT_FOUND);
		}

		return withOpenAdministrativeIssues(patientMapper.map2DTO(patient));
	}

	@GetMapping(value = "/patients/nextcode")
	public Integer getPatientNextCode() throws OHServiceException {
		LOGGER.info("Get patient next code.");
		return patientManager.getNextPatientCode();
	}

	@DeleteMapping(value = "/patients/{code}")
	public boolean deletePatient(@PathVariable int code) throws OHServiceException {
		LOGGER.info("Delete patient code: '{}'.", code);
		Patient patient = patientManager.getPatientById(code);

		if (patient == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not found."), HttpStatus.NOT_FOUND);
		}

		try {
			patientManager.deletePatient(patient);
			return true;
		} catch (OHServiceException serviceException) {
			throw new OHAPIException(new OHExceptionMessage("Patient not deleted."));
		}
	}

	/**
	 * Irreversibly anonymize the personal identification data of a {@link Patient}. The clinical records are
	 * preserved for statistical use. Requires the {@code patient.anonymize} permission.
	 *
	 * @param code the code of the patient to anonymize.
	 * @return {@code true} if the patient has been anonymized.
	 * @throws OHServiceException When failed to anonymize the patient.
	 */
	@DeleteMapping(value = "/patients/{code}/personal-data")
	@Operation(summary = "Irreversibly anonymize a patient's personal data.")
	public boolean anonymizePatient(@PathVariable int code) throws OHServiceException {
		LOGGER.info("Anonymize personal data of patient code: '{}'.", code);
		Patient patient = patientManager.getPatientById(code);

		if (patient == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not found."), HttpStatus.NOT_FOUND);
		}

		patientManager.anonymizePatient(code);
		return true;
	}

	/**
	 * Lists the non-empty notes of a {@link Patient} and of its records, which the anonymization does not change and the user
	 * has to review by hand. Requires the {@code patient.anonymize} permission.
	 *
	 * @param code the code of the patient.
	 * @return the notes of the patient, oldest first.
	 * @throws OHServiceException When failed to read the notes.
	 */
	@GetMapping(value = "/patients/{code}/notes")
	@Operation(summary = "The notes of a patient and of its records, to review by hand before the anonymization.")
	public List<PatientNoteDTO> getPatientNotes(@PathVariable int code) throws OHServiceException {
		LOGGER.info("Get the notes of patient code: '{}'.", code);
		return patientManager.getPatientNotes(code).stream().map(PatientNoteDTO::from).toList();
	}

	@GetMapping(value = "/patients/merge")
	public boolean mergePatients(@RequestParam int mergedcode, @RequestParam int code2) throws OHServiceException {
		LOGGER.info("Merge patient for code '{}' in patient for code '{}'.", code2, mergedcode);
		Patient mergedPatient = patientManager.getPatientById(mergedcode);
		Patient patient2 = patientManager.getPatientById(code2);
		if (mergedPatient == null || patient2 == null) {
			throw new OHAPIException(new OHExceptionMessage("Patient not found."), HttpStatus.NOT_FOUND);
		}

		try {
			patientManager.mergePatient(mergedPatient, patient2);
			return true;
		} catch (OHDataValidationException validationException) {
			// the reason the merge is refused (e.g. an anonymized patient) reaches the client
			throw validationException;
		} catch (OHServiceException serviceException) {
			throw new OHAPIException(new OHExceptionMessage("Patients not merged."));
		}
	}

	@GetMapping(value = "/patients/cities")
	public List<String> getPatientCities() throws OHServiceException {
		LOGGER.info("Get all cities of the patients.");

		return patientManager.getCities();
	}
	
	@PostMapping("/patients/by-codes")
    public List<PatientDTO> getPatientByCodes(@RequestBody List<Integer> codes) throws OHServiceException {
		if (codes == null || codes.isEmpty()) {
			throw new OHAPIException(new OHExceptionMessage("The list of patients' codes cannot be empty."));
		}
		List<Patient> patients = patientManager.getPatientByCodes(codes);
		if (patients == null || patients.isEmpty()) {
			throw new OHAPIException(new OHExceptionMessage("Patient not found."), HttpStatus.NOT_FOUND);
		}
		List<PatientDTO> patientsDTO = patientMapper.map2DTOList(patients);
        return withOpenAdministrativeIssues(patientsDTO);
    }

	/**
	 * Carry the open administrative issues of the patient on its DTO.
	 */
	private PatientDTO withOpenAdministrativeIssues(PatientDTO patientDTO) throws OHServiceException {
		patientDTO.setAdministrativeIssues(patientAdminIssueMapper.map2DTOList(patientAdminIssueManager.getOpenIssues(patientDTO.getCode())));
		return patientDTO;
	}

	/**
	 * Carry the open administrative issues of each patient on its DTO, read with a single query.
	 */
	private List<PatientDTO> withOpenAdministrativeIssues(List<PatientDTO> patientsDTO) throws OHServiceException {
		if (patientsDTO.isEmpty()) {
			return patientsDTO;
		}
		Map<Integer, List<PatientAdminIssue>> openIssues = patientAdminIssueManager
			.getOpenIssues(patientsDTO.stream().map(PatientDTO::getCode).toList())
			.stream()
			.collect(Collectors.groupingBy(issue -> issue.getPatient().getCode()));
		for (PatientDTO patientDTO : patientsDTO) {
			patientDTO.setAdministrativeIssues(patientAdminIssueMapper.map2DTOList(openIssues.getOrDefault(patientDTO.getCode(), List.of())));
		}
		return patientsDTO;
	}
}
