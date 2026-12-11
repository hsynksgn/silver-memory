-- =====================================================================
-- V1: Veritabanı eklentileri
-- pgvector eklentisi 'vector' kolon tipini ve <=> (kosinüs uzaklığı)
-- operatörünü ekler. Docker'daki pgvector/pgvector:pg16 imajında yüklüdür.
-- =====================================================================
CREATE EXTENSION IF NOT EXISTS vector;
