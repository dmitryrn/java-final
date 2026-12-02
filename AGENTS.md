
# Integration testing rules

- Assert the entire API response: status and full body, including the absence of unexpected fields.
- When checking database state, preferably query every row and column of the affected table; assert the row count and every field of each row.
- Check dynamic values (such as IDs, hashes, and timestamps) separately without ignoring the remaining fields.
