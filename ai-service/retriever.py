import os

from pgvector import Vector

from database import get_connection
from embeddings import generate_embedding


def retrieve_documents(query: str, top_k: int = 3):

    if not 1 <= top_k <= 10:
        raise ValueError("top_k must be between 1 and 10")

    query_embedding = Vector(
        generate_embedding(query)
    )

    with get_connection() as conn:

        rows = conn.execute("""
            SELECT
                document_id,
                title,
                content,
                embedding <=> %s AS distance
            FROM knowledge_documents
            WHERE embedding_model = %s
            ORDER BY distance ASC
            LIMIT %s
        """, (
            query_embedding,
            os.environ["OPENAI_EMBEDDING_MODEL"],
            top_k
        )).fetchall()

    return [
        {
            "document_id": row[0],
            "title": row[1],
            "content": row[2],
            "similarity": float(1 - row[3])
        }
        for row in rows
    ]