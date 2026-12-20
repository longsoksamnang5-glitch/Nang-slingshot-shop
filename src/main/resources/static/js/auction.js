(() => {
    "use strict";

    const formatPrice = value => Number(value).toFixed(2);
    const formatDuration = seconds => {
        const safeSeconds = Math.max(0, Math.floor(seconds));
        const days = Math.floor(safeSeconds / 86400);
        const hours = Math.floor((safeSeconds % 86400) / 3600);
        const minutes = Math.floor((safeSeconds % 3600) / 60);
        const remaining = safeSeconds % 60;
        const clock = [hours, minutes, remaining].map(value => String(value).padStart(2, "0")).join(":");
        return days > 0 ? `${days}d ${clock}` : clock;
    };

    document.querySelectorAll(".auction-countdown").forEach(element => {
        if (element.closest(".auction-page[data-live-url]")) return;
        const endAt = Date.parse(element.dataset.end || "");
        const serverNow = Date.parse(element.dataset.serverNow || element.closest("[data-server-now]")?.dataset.serverNow || "");
        if (Number.isNaN(endAt)) return;
        let serverOffset = Number.isNaN(serverNow) ? 0 : serverNow - Date.now();
        const update = () => {
            const remaining = Math.ceil((endAt - (Date.now() + serverOffset)) / 1000);
            element.textContent = remaining <= 0 ? "Ended" : formatDuration(remaining);
        };
        update();
        window.setInterval(update, 1000);
    });

    const page = document.querySelector(".auction-page[data-live-url]");
    if (page) {
        const priceElement = document.getElementById("current-price");
        const minElement = document.getElementById("minimum-bid");
        const countElement = document.getElementById("bid-count");
        const history = document.getElementById("bid-history");
        const countdown = document.getElementById("auction-countdown");
        const liveStatus = document.getElementById("live-status");
        const form = document.getElementById("bid-form");
        const amountInput = document.getElementById("bid-amount");
        const winningBanner = document.getElementById("winning-banner");
        const outbidBanner = document.getElementById("outbid-banner");
        const endedMessage = document.getElementById("auction-ended-message");
        const customer = page.dataset.customer === "true";
        let serverOffset = Date.parse(page.dataset.serverNow || "") - Date.now();
        let lastLiveData = null;
        let polling = true;

        const updateCountdown = () => {
            if (!countdown || !lastLiveData) return;
            const endAt = Date.parse(lastLiveData.endTime);
            const now = Date.now() + serverOffset;
            countdown.textContent = Number.isNaN(endAt) ? "--:--:--" : formatDuration(Math.ceil((endAt - now) / 1000));
        };

        const renderBids = bids => {
            if (!history) return;
            history.replaceChildren();
            if (!bids.length) {
                const row = document.createElement("tr");
                const cell = document.createElement("td");
                cell.colSpan = 3;
                cell.className = "text-center text-secondary py-4";
                cell.textContent = "No bids yet. Be the first.";
                row.append(cell);
                history.append(row);
                return;
            }
            bids.forEach(bid => {
                const row = document.createElement("tr");
                const name = document.createElement("td");
                const amount = document.createElement("td");
                const time = document.createElement("td");
                name.textContent = bid.bidderName;
                amount.textContent = `$${formatPrice(bid.amount)}`;
                time.className = "text-end";
                time.textContent = new Date(bid.placedAt).toLocaleString();
                row.append(name, amount, time);
                history.append(row);
            });
        };

        const updateMyState = async () => {
            if (!customer || !page.dataset.stateUrl || !form) return;
            const response = await fetch(page.dataset.stateUrl, {
                headers: { "Accept": "application/json" },
                credentials: "same-origin"
            });
            if (!response.ok) throw new Error(`Account status request failed (${response.status})`);
            const state = await response.json();
            winningBanner.hidden = !state.winning || lastLiveData?.status !== "ACTIVE";
            outbidBanner.hidden = !state.outbid || lastLiveData?.status !== "ACTIVE";
            form.closest(".auction-bid-panel").hidden =
                state.winning || lastLiveData?.status !== "ACTIVE";
        };

        const poll = async () => {
            if (!polling) return;
            try {
                const response = await fetch(page.dataset.liveUrl, {
                    headers: { "Accept": "application/json" },
                    credentials: "same-origin"
                });
                if (!response.ok) throw new Error(`Live auction request failed (${response.status})`);
                lastLiveData = await response.json();
                serverOffset = Date.parse(lastLiveData.serverNow) - Date.now();
                priceElement.textContent = formatPrice(lastLiveData.currentPrice);
                minElement.textContent = formatPrice(lastLiveData.minNextBid);
                countElement.textContent = lastLiveData.bidCount;
                amountInput?.setAttribute("min", formatPrice(lastLiveData.minNextBid));
                if (amountInput && Number(amountInput.value) < Number(lastLiveData.minNextBid)) {
                    amountInput.value = formatPrice(lastLiveData.minNextBid);
                }
                renderBids(lastLiveData.newestBids);
                updateCountdown();
                if (lastLiveData.status === "ENDED" || lastLiveData.status === "CANCELLED") {
                    polling = false;
                    if (endedMessage) {
                        endedMessage.textContent = lastLiveData.status === "CANCELLED"
                            ? "This auction was cancelled." : "This auction has ended.";
                        endedMessage.hidden = false;
                    }
                    if (winningBanner) winningBanner.hidden = true;
                    if (outbidBanner) outbidBanner.hidden = true;
                    if (form) form.closest(".auction-bid-panel").hidden = true;
                    if (liveStatus) liveStatus.textContent = "Auction ended";
                } else if (customer) {
                    await updateMyState();
                }
            } catch (error) {
                if (liveStatus) {
                    liveStatus.textContent = "Live updates unavailable; refresh to retry.";
                    liveStatus.classList.remove("text-success");
                    liveStatus.classList.add("text-warning");
                }
                console.error(error);
            }
        };

        if (countdown) window.setInterval(updateCountdown, 1000);
        poll();
        const pollTimer = window.setInterval(() => {
            if (polling) poll();
            else window.clearInterval(pollTimer);
        }, 5000);

        document.querySelectorAll(".bid-quick").forEach(button => {
            button.addEventListener("click", () => {
                const minimum = Number(minElement.textContent.replace(/,/g, ""));
                const multiplier = Number(button.dataset.multiplier || "1");
                if (amountInput) amountInput.value = formatPrice(minimum * multiplier);
            });
        });

        if (form) {
            let confirmed = false;
            const modalElement = document.getElementById("bid-confirm-modal");
            const modal = modalElement && window.bootstrap ? new bootstrap.Modal(modalElement) : null;
            form.addEventListener("submit", event => {
                if (confirmed) {
                    const submit = document.getElementById("bid-submit");
                    if (submit) submit.disabled = true;
                    return;
                }
                event.preventDefault();
                const value = Number(amountInput.value);
                if (!Number.isFinite(value) || value < Number(amountInput.min)) {
                    amountInput.reportValidity();
                    return;
                }
                document.getElementById("confirm-bid-amount").textContent = formatPrice(value);
                if (modal) modal.show();
                else if (window.confirm(`You are about to bid $${formatPrice(value)}. Bids cannot be withdrawn.`)) {
                    confirmed = true;
                    form.requestSubmit();
                }
            });
            document.getElementById("confirm-bid-submit")?.addEventListener("click", () => {
                confirmed = true;
                modal?.hide();
                form.requestSubmit();
            });
        }
    }

    document.querySelectorAll("[data-single-submit]").forEach(button => {
        button.form?.addEventListener("submit", () => {
            button.disabled = true;
            button.setAttribute("aria-busy", "true");
        });
    });

    document.querySelectorAll("[data-auction-gallery]").forEach(gallery => {
        const mainImage = gallery.querySelector("#gallery-main-image");
        const thumbnails = gallery.parentElement.querySelectorAll(".auction-thumbnail");
        thumbnails.forEach(thumbnail => {
            thumbnail.addEventListener("click", () => {
                if (!mainImage) return;
                mainImage.src = thumbnail.dataset.image;
                thumbnails.forEach(item => item.classList.toggle("active", item === thumbnail));
            });
        });
    });

    const startingPrice = document.getElementById("startingPrice");
    const increment = document.getElementById("minIncrement");
    const preview = document.getElementById("increment-preview");
    const updatePreview = () => {
        if (!startingPrice || !increment || !preview) return;
        const start = Number(startingPrice.value);
        const step = Number(increment.value);
        preview.textContent = Number.isFinite(start) && Number.isFinite(step) && start > 0 && step > 0
            ? `A bid must be at least $${(start + step).toFixed(2)} after the first bid.`
            : "Enter a starting price and minimum increment.";
    };
    startingPrice?.addEventListener("input", updatePreview);
    increment?.addEventListener("input", updatePreview);
    updatePreview();

    const saleMode = document.getElementById("saleMode");
    const productStatus = document.getElementById("status");
    const enforceAuctionStatus = () => {
        if (saleMode?.value === "AUCTION" && productStatus) {
            productStatus.value = "INACTIVE";
            productStatus.disabled = true;
        } else if (productStatus) {
            productStatus.disabled = false;
        }
    };
    saleMode?.addEventListener("change", enforceAuctionStatus);
    enforceAuctionStatus();
})();
