(() => {
    "use strict";

    document.querySelectorAll("[data-single-submit]").forEach(button => {
        button.form?.addEventListener("submit", () => {
            button.disabled = true;
            button.setAttribute("aria-busy", "true");
        });
    });

    document.querySelectorAll("[data-image-gallery]").forEach(gallery => {
        const mainImage = gallery.querySelector("#gallery-main-image");
        const thumbnails = gallery.parentElement.querySelectorAll(".second-hand-thumbnail");
        thumbnails.forEach(thumbnail => {
            thumbnail.addEventListener("click", () => {
                if (!mainImage) return;
                mainImage.src = thumbnail.dataset.image;
                thumbnails.forEach(item => item.classList.toggle("active", item === thumbnail));
            });
        });
    });
})();
