const analysisFile = document.getElementById("file");

analysisFile.addEventListener("change", () => {
    const maxBytes = Number(analysisFile.dataset.maxBytes);
    const file = analysisFile.files[0];
    const tooLarge = file && maxBytes >= 0 && file.size > maxBytes;
    analysisFile.setCustomValidity(tooLarge ? "Розмір фотографії перевищує дозволений ліміт." : "");
    if (tooLarge) {
        analysisFile.reportValidity();
    }
});
