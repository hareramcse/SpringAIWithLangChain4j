package com.hs.spring_ai_help_desk.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.hs.spring_ai_help_desk.entity.Priority;
import com.hs.spring_ai_help_desk.entity.Status;
import com.hs.spring_ai_help_desk.entity.Ticket;

public record TicketResponse(
		UUID id,
		String referenceNumber,
		String summary,
		String description,
		Priority priority,
		String category,
		String email,
		Status status,
		LocalDateTime createdOn,
		LocalDateTime updatedOn) {

	public static TicketResponse from(Ticket ticket) {
		return new TicketResponse(
				ticket.getId(),
				ticket.getReferenceNumber(),
				ticket.getSummary(),
				ticket.getDescription(),
				ticket.getPriority(),
				ticket.getCategory(),
				ticket.getEmail(),
				ticket.getStatus(),
				ticket.getCreatedOn(),
				ticket.getUpdatedOn());
	}

}