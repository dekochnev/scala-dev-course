SELECT 'CREATE DATABASE phonebook_test'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'phonebook_test')\gexec

SELECT 'CREATE DATABASE users'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'users')\gexec
