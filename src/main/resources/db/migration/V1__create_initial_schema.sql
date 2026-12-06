CREATE TABLE app_users (
    id UUID PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('USER', 'ADMIN'))
);

CREATE TABLE content (
    id UUID PRIMARY KEY,
    type VARCHAR(20) NOT NULL CHECK (type IN ('ARTICLE', 'VIDEO', 'PODCAST')),
    title VARCHAR(255) NOT NULL,
    text TEXT,
    author VARCHAR(255),
    publication_date DATE,
    url VARCHAR(255),
    audio_url VARCHAR(255),
    duration_seconds INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE content_episodes (
    content_id UUID NOT NULL REFERENCES content(id),
    episode_order INTEGER NOT NULL,
    number INTEGER,
    title VARCHAR(255),
    duration_seconds INTEGER,
    PRIMARY KEY (content_id, episode_order)
);
