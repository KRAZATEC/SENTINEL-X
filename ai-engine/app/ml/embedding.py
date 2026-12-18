from sklearn.feature_extraction.text import HashingVectorizer


def embed(text):
    return (
        HashingVectorizer(
            n_features=256, alternate_sign=False, norm="l2", ngram_range=(1, 2)
        )
        .transform([text])
        .toarray()[0]
        .tolist()
    )
