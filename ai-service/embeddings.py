import os

from dotenv import load_dotenv
from openai import OpenAI

load_dotenv()


def generate_embedding(text: str) -> list[float]:

    if not text.strip():
        raise ValueError("Text cannot be empty")

    client = OpenAI()

    response = client.embeddings.create(
        model=os.environ["OPENAI_EMBEDDING_MODEL"],
        input=text,
        encoding_format="float"
    )

    return response.data[0].embedding