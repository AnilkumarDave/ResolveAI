import os
import re
from pathlib import Path

from pgvector import Vector

from database import get_connection
from embeddings import generate_embedding


KNOWLEDGE_BASE_DIR = (
    Path(__file__).resolve().parent.parent
    / "knowledge-base"
)


def ingest_documents():

    files = sorted(KNOWLEDGE_BASE_DIR.glob("*.md"))

    if not files:
        raise ValueError("No knowledge base documents found")

    records = []
    document_ids = set()

    for file in files:

        content = file.read_text(encoding="utf-8-sig")

        if not content.strip():
            raise ValueError(f"Empty document: {file.name}")

        match = re.search(
            r"Document ID:\s*(KB-\d+)",
            content
        )

        if not match:
            raise ValueError(
                f"Document ID missing: {file.name}"
            )

        document_id = match.group(1)

        if document_id in document_ids:
            raise ValueError(
                f"Duplicate document ID: {document_id}"
            )

        document_ids.add(document_id)

        title = content.splitlines()[0].lstrip("# ").strip()

        print(f"Processing: {document_id} - {file.name}")

        embedding = generate_embedding(content)

        if len(embedding) != 1536:
            raise ValueError("Unexpected embedding dimensions")

        records.append((
            document_id,
            file.name,
            title,
            content,
            Vector(embedding),
            os.environ["OPENAI_EMBEDDING_MODEL"]
        ))

    with get_connection() as conn:

        for record in records:

            conn.execute("""
                INSERT INTO knowledge_documents (
                    document_id,
                    filename,
                    title,
                    content,
                    embedding,
                    embedding_model
                )
                VALUES (%s, %s, %s, %s, %s, %s)

                ON CONFLICT (document_id)
                DO UPDATE SET
                    filename = EXCLUDED.filename,
                    title = EXCLUDED.title,
                    content = EXCLUDED.content,
                    embedding = EXCLUDED.embedding,
                    embedding_model = EXCLUDED.embedding_model,
                    updated_at = NOW()
            """, record)

    print(
        f"Successfully ingested {len(records)} documents"
    )


if __name__ == "__main__":
    ingest_documents()