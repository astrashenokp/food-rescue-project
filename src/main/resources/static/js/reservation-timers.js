const timers = document.querySelectorAll("[data-reserved-until]");

function updateTimers() {
    for (const timer of timers) {
        const remaining = Math.ceil((Date.parse(timer.dataset.reservedUntil) - Date.now()) / 1000);
        if (remaining <= 0) {
            timer.textContent = "Час минув";
            continue;
        }
        const minutes = Math.floor(remaining / 60);
        const seconds = String(remaining % 60).padStart(2, "0");
        timer.textContent = `Залишилося ${minutes}:${seconds}`;
    }
}

if (timers.length > 0) {
    updateTimers();
    setInterval(updateTimers, 1000);
}
