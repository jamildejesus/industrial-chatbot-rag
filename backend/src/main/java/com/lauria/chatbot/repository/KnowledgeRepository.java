package com.lauria.chatbot.repository;

import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.*;
import com.lauria.chatbot.config.GcpProperties;
import com.lauria.chatbot.model.KnowledgeEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.concurrent.ExecutionException;

@Repository
public class KnowledgeRepository {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeRepository.class);

    private final Firestore firestore;
    private final GcpProperties gcpProperties;

    public KnowledgeRepository(Firestore firestore, GcpProperties gcpProperties) {
        this.firestore = firestore;
        this.gcpProperties = gcpProperties;
    }

    public void save(KnowledgeEntry entry) {
        try {
            Map<String, Object> document = toFirestoreMap(entry);
            String docId = entry.getId() != null ? entry.getId() : UUID.randomUUID().toString();
            CollectionReference collection = firestore.collection(gcpProperties.getFirestore().getCollection());
            ApiFuture<WriteResult> future = collection.document(docId).set(document);
            future.get();
            log.debug("Entrada guardada en Firestore con ID: {}", docId);
        } catch (InterruptedException | ExecutionException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Error guardando entrada en Firestore", e);
        }
    }

    public void saveAll(List<KnowledgeEntry> entries) {
        WriteBatch batch = firestore.batch();
        CollectionReference collection = firestore.collection(gcpProperties.getFirestore().getCollection());
        for (KnowledgeEntry entry : entries) {
            String docId = entry.getId() != null ? entry.getId() : UUID.randomUUID().toString();
            DocumentReference ref = collection.document(docId);
            batch.set(ref, toFirestoreMap(entry));
        }
        try {
            batch.commit().get();
            log.info("Lote de {} entradas guardadas en Firestore", entries.size());
        } catch (InterruptedException | ExecutionException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Error guardando lote en Firestore", e);
        }
    }

    public List<KnowledgeEntry> findAll() {
        try {
            CollectionReference collection = firestore.collection(gcpProperties.getFirestore().getCollection());
            ApiFuture<QuerySnapshot> future = collection.get();
            QuerySnapshot snapshot = future.get();
            List<KnowledgeEntry> entries = new ArrayList<>();
            for (QueryDocumentSnapshot doc : snapshot.getDocuments()) {
                entries.add(fromFirestoreMap(doc.getId(), doc.getData()));
            }
            log.debug("Recuperadas {} entradas de Firestore", entries.size());
            return entries;
        } catch (InterruptedException | ExecutionException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Error recuperando entradas de Firestore", e);
        }
    }

    public void deleteAll() {
        try {
            CollectionReference collection = firestore.collection(gcpProperties.getFirestore().getCollection());
            ApiFuture<QuerySnapshot> future = collection.get();
            QuerySnapshot snapshot = future.get();
            WriteBatch batch = firestore.batch();
            for (QueryDocumentSnapshot doc : snapshot.getDocuments()) {
                batch.delete(doc.getReference());
            }
            batch.commit().get();
            log.info("Colección limpiada en Firestore");
        } catch (InterruptedException | ExecutionException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Error eliminando entradas de Firestore", e);
        }
    }

    @SuppressWarnings("unchecked")
    private KnowledgeEntry fromFirestoreMap(String id, Map<String, Object> data) {
        Map<String, Object> contextoMap = (Map<String, Object>) data.getOrDefault("contexto", Map.of());
        Map<String, Object> analisisMap = (Map<String, Object>) data.getOrDefault("analisis", Map.of());

        List<Double> embedding = new ArrayList<>();
        Object rawEmbedding = data.get("embedding");
        if (rawEmbedding instanceof List<?> rawList) {
            for (Object val : rawList) {
                if (val instanceof Number num) {
                    embedding.add(num.doubleValue());
                }
            }
        }

        return KnowledgeEntry.builder()
                .id(id)
                .problema(String.valueOf(data.getOrDefault("problema", "")))
                .sintomas((List<String>) data.getOrDefault("sintomas", List.of()))
                .contexto(KnowledgeEntry.KnowledgeContext.builder()
                        .who(String.valueOf(contextoMap.getOrDefault("who", "")))
                        .when(String.valueOf(contextoMap.getOrDefault("when", "")))
                        .where(String.valueOf(contextoMap.getOrDefault("where", "")))
                        .how(String.valueOf(contextoMap.getOrDefault("how", "")))
                        .howMuch(String.valueOf(contextoMap.getOrDefault("howMuch", "")))
                        .build())
                .analisis(KnowledgeEntry.KnowledgeAnalysis.builder()
                        .why(String.valueOf(analisisMap.getOrDefault("why", "")))
                        .build())
                .causaRaiz(String.valueOf(data.getOrDefault("causaRaiz", "")))
                .contramedidaRapida(String.valueOf(data.getOrDefault("contramedidaRapida", "")))
                .contramedida(String.valueOf(data.getOrDefault("contramedida", "")))
                .embedding(embedding)
                .build();
    }

    private Map<String, Object> toFirestoreMap(KnowledgeEntry entry) {
        Map<String, Object> doc = new HashMap<>();
        doc.put("problema", entry.getProblema());
        doc.put("sintomas", entry.getSintomas());
        doc.put("causaRaiz", entry.getCausaRaiz());
        doc.put("contramedidaRapida", entry.getContramedidaRapida());
        doc.put("contramedida", entry.getContramedida());
        doc.put("embedding", entry.getEmbedding());

        if (entry.getContexto() != null) {
            Map<String, Object> ctx = new HashMap<>();
            ctx.put("who", entry.getContexto().getWho());
            ctx.put("when", entry.getContexto().getWhen());
            ctx.put("where", entry.getContexto().getWhere());
            ctx.put("how", entry.getContexto().getHow());
            ctx.put("howMuch", entry.getContexto().getHowMuch());
            doc.put("contexto", ctx);
        }

        if (entry.getAnalisis() != null) {
            Map<String, Object> analysis = new HashMap<>();
            analysis.put("why", entry.getAnalisis().getWhy());
            doc.put("analisis", analysis);
        }

        return doc;
    }
}
