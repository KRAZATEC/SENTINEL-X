up:
	docker compose up --build --wait
verify:
	pwsh -File scripts/verify-foundation.ps1
down:
	docker compose down
