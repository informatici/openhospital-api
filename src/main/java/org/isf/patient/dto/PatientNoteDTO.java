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
package org.isf.patient.dto;

import java.time.LocalDateTime;

import org.isf.patient.model.PatientNote;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A non-empty note of a patient or of one of its records")
public record PatientNoteDTO(
	@Schema(description = "Where the note is", example = "ADMISSION") PatientNote.Source source,
	@Schema(description = "The id of that record", example = "12") Integer recordId,
	@Schema(description = "The date of that record", example = "2020-03-19T14:58:00") LocalDateTime date,
	@Schema(description = "The note") String text,
	@Schema(description = "The field of the record that holds the note, only for the anamnesis", example = "PAT_ALLERGY") PatientNote.Field field) {

	public static PatientNoteDTO from(PatientNote note) {
		return new PatientNoteDTO(note.source(), note.recordId(), note.date(), note.text(), note.field());
	}
}
