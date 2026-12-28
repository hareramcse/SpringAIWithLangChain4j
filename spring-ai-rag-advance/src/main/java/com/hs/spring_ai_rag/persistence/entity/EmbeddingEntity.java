package com.hs.spring_ai_rag.persistence.entity;

import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "langchain4j_embeddings")
public class EmbeddingEntity {

	@Id
	@Column(name = "embedding_id", nullable = false, updatable = false)
	private UUID embeddingId;

	@Column(name = "embedding", nullable = false, columnDefinition = "vector(512)")
	@JdbcTypeCode(SqlTypes.VECTOR)
	private float[] embedding;

	@Column(columnDefinition = "text")
	private String text;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "json")
	private Map<String, Object> metadata;

	protected EmbeddingEntity() {
	}

	public EmbeddingEntity(UUID embeddingId, float[] embedding, String text, Map<String, Object> metadata) {
		this.embeddingId = embeddingId;
		this.embedding = embedding;
		this.text = text;
		this.metadata = metadata;
	}

	public UUID getEmbeddingId() {
		return embeddingId;
	}

	public void setEmbeddingId(UUID embeddingId) {
		this.embeddingId = embeddingId;
	}

	public float[] getEmbedding() {
		return embedding;
	}

	public void setEmbedding(float[] embedding) {
		this.embedding = embedding;
	}

	public String getText() {
		return text;
	}

	public void setText(String text) {
		this.text = text;
	}

	public Map<String, Object> getMetadata() {
		return metadata;
	}

	public void setMetadata(Map<String, Object> metadata) {
		this.metadata = metadata;
	}
}