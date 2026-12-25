(() => {
    "use strict";

    document.querySelectorAll("[data-single-submit]").forEach(button => {
        button.form?.addEventListener("submit", event => {
            if (event.defaultPrevented) return;
            button.disabled = true;
            button.setAttribute("aria-busy", "true");
        });
    });

    const photoForm = document.getElementById("second-hand-form");
    if (photoForm) {
        const input = document.getElementById("images");
        const preview = document.getElementById("new-photo-previews");
        const count = document.getElementById("photo-count");
        const validation = document.getElementById("photo-validation");
        const existing = document.getElementById("existing-photos");
        let selectedFiles = [];
        let selectedCover = null;
        let objectUrls = [];

        const retainedCount = () => existing
            ? existing.querySelectorAll(".existing-photo input[name='keepImageIds']:checked").length
            : 0;

        const renderCount = () => {
            const total = retainedCount() + selectedFiles.length;
            count.textContent = `${total}/3 photos${total > 8 ? " — maximum is 8" : ""}`;
            count.classList.toggle("text-danger", total < 3 || total > 8);
            count.classList.toggle("text-success", total >= 3 && total <= 8);
            validation.hidden = total >= 3 && total <= 8;
        };

        const updateInputFiles = () => {
            const transfer = new DataTransfer();
            selectedFiles.forEach(file => transfer.items.add(file));
            input.files = transfer.files;
        };

        const renderPreviews = () => {
            objectUrls.forEach(url => URL.revokeObjectURL(url));
            objectUrls = [];
            preview.replaceChildren();
            selectedFiles.forEach((file, index) => {
                const tile = document.createElement("div");
                tile.className = "second-hand-photo-tile";

                const image = document.createElement("img");
                image.alt = `Selected photo ${index + 1}`;
                const url = URL.createObjectURL(file);
                objectUrls.push(url);
                image.src = url;
                tile.append(image);

                const remove = document.createElement("button");
                remove.type = "button";
                remove.className = "btn btn-sm btn-outline-danger photo-remove";
                remove.textContent = "Remove";
                remove.setAttribute("aria-label", `Remove selected photo ${index + 1}`);
                remove.addEventListener("click", () => {
                    const selectedCoverIndex = selectedCover?.match(/^new-(\d)$/);
                    const coverIndex = selectedCoverIndex ? Number(selectedCoverIndex[1]) : null;
                    selectedFiles.splice(index, 1);
                    if (coverIndex === index) selectedCover = null;
                    else if (coverIndex > index) selectedCover = `new-${coverIndex - 1}`;
                    updateInputFiles();
                    renderPreviews();
                    renderCount();
                });
                tile.append(remove);

                const coverLabel = document.createElement("label");
                coverLabel.className = "cover-choice";
                const cover = document.createElement("input");
                cover.type = "radio";
                cover.name = "coverPhoto";
                cover.value = `new-${index}`;
                cover.checked = selectedCover === cover.value;
                cover.setAttribute("aria-label", `Use selected photo ${index + 1} as cover`);
                cover.addEventListener("change", () => {
                    selectedCover = cover.value;
                });
                coverLabel.append(cover, document.createTextNode(" Cover photo"));
                tile.append(coverLabel);
                preview.append(tile);
            });
        };

        input.addEventListener("change", () => {
            const currentCover = photoForm.querySelector("input[name='coverPhoto']:checked");
            if (currentCover) selectedCover = currentCover.value;
            selectedFiles = Array.from(input.files || []);
            if (selectedCover?.startsWith("new-")
                && Number(selectedCover.slice(4)) >= selectedFiles.length) selectedCover = null;
            if (!selectedCover && selectedFiles.length) selectedCover = "new-0";
            updateInputFiles();
            renderPreviews();
            renderCount();
        });

        if (existing) {
            existing.querySelectorAll(".existing-photo").forEach(tile => {
                const keep = tile.querySelector("input[name='keepImageIds']");
                const cover = tile.querySelector("input[name='coverPhoto']");
                const remove = tile.querySelector(".photo-remove");
                if (cover.checked) selectedCover = cover.value;
                cover.addEventListener("change", () => {
                    selectedCover = cover.value;
                });
                keep.addEventListener("change", () => {
                    tile.classList.toggle("photo-removed", !keep.checked);
                    if (!keep.checked && cover.checked) {
                        const replacement = existing.querySelector(".existing-photo input[name='keepImageIds']:checked");
                        if (replacement) {
                            const replacementCover = replacement.closest(".existing-photo")
                                .querySelector("input[name='coverPhoto']");
                            replacementCover.checked = true;
                            selectedCover = replacementCover.value;
                        } else if (selectedFiles.length) {
                            selectedCover = "new-0";
                            const newCover = preview.querySelector("input[name='coverPhoto']");
                            if (newCover) newCover.checked = true;
                        } else {
                            selectedCover = null;
                        }
                    }
                    renderCount();
                });
                remove.addEventListener("click", () => {
                    keep.checked = false;
                    keep.dispatchEvent(new Event("change", { bubbles: true }));
                });
            });
        }

        photoForm.addEventListener("submit", event => {
            const total = retainedCount() + selectedFiles.length;
            if (total < 3 || total > 8) {
                event.preventDefault();
                validation.hidden = false;
                input.focus();
            }
        });
        renderCount();
    }

    document.querySelectorAll("[data-image-gallery]").forEach(gallery => {
        const mainImage = gallery.querySelector("#gallery-main-image");
        const thumbnails = gallery.parentElement.querySelectorAll(".second-hand-thumbnail");
        const images = Array.from(thumbnails, thumbnail => thumbnail.dataset.image);
        const openButton = gallery.querySelector("[data-gallery-open]");
        let activeIndex = Math.max(0, images.indexOf(mainImage?.src));
        let touchStartX = null;
        const showImage = index => {
            if (!mainImage || images.length === 0) return;
            activeIndex = (index + images.length) % images.length;
            mainImage.src = images[activeIndex];
            thumbnails.forEach((item, itemIndex) => item.classList.toggle("active", itemIndex === activeIndex));
        };
        thumbnails.forEach(thumbnail => {
            thumbnail.addEventListener("click", () => {
                showImage(Array.from(thumbnails).indexOf(thumbnail));
            });
        });
        if (mainImage && openButton) {
            openButton.addEventListener("click", () => {
                const dialog = document.getElementById("photo-enlargement");
                const enlarged = dialog?.querySelector("img");
                if (dialog && enlarged) {
                    enlarged.src = mainImage.src;
                    enlarged.alt = mainImage.alt;
                    dialog.showModal();
                }
            });
            gallery.addEventListener("touchstart", event => {
                touchStartX = event.changedTouches[0].clientX;
            }, { passive: true });
            gallery.addEventListener("touchend", event => {
                if (touchStartX === null || images.length < 2) return;
                const delta = event.changedTouches[0].clientX - touchStartX;
                if (Math.abs(delta) > 40) showImage(activeIndex + (delta < 0 ? 1 : -1));
                touchStartX = null;
            }, { passive: true });
        }
        const dialog = document.getElementById("photo-enlargement");
        dialog?.querySelector("[data-dialog-close]")?.addEventListener("click", () => dialog.close());
    });
})();
