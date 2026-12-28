from database import get_connection


def initialize_database():

    with get_connection() as conn:

        conn.execute("""
            CREATE TABLE IF NOT EXISTS knowledge_documents (
                document_id VARCHAR(50) PRIMARY KEY,
                filename VARCHAR(255) NOT NULL,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                embedding VECTOR(1536) NOT NULL,
                embedding_model VARCHAR(100) NOT NULL,
                created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
            )
        """)

    print("Knowledge base table initialized successfully")


if __name__ == "__main__":
    initialize_database()