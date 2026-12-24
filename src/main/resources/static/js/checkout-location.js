(function () {
    "use strict";

    var mapElement = document.getElementById("deliveryMap");
    if (!mapElement || typeof L === "undefined") return;

    var button = document.getElementById("useCurrentLocation");
    var saveButton = document.getElementById("saveDeliveryAddress");
    var statusElement = document.getElementById("locationStatus");
    var errorElement = document.getElementById("locationError");
    var addressInput = document.getElementById("shippingAddress");
    var noteInput = document.getElementById("note");
    var latitudeInput = document.getElementById("latitude");
    var longitudeInput = document.getElementById("longitude");
    var savedAddressSelect = document.getElementById("savedAddress");
    var reverseTimer = null;
    var lastReverseKey = "";

    var map = L.map(mapElement).setView([11.5564, 104.9282], 13);
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
        maxZoom: 19,
        attribution: "&copy; <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap</a> contributors"
    }).addTo(map);

    var marker = L.marker(map.getCenter(), { draggable: true }).addTo(map);
    function csrfToken() {
        var csrfInput = document.querySelector("#checkoutForm input[name=_csrf]");
        if (csrfInput) return csrfInput.value;
        csrfInput = document.querySelector("#checkoutForm input[type=hidden][name]");
        return csrfInput ? csrfInput.value : "";
    }

    function csrfHeaderName() {
        var csrfInput = document.querySelector("#checkoutForm input[name=_csrf]");
        return csrfInput ? "X-CSRF-TOKEN" : "X-CSRF-TOKEN";
    }

    function showStatus(message) {
        statusElement.textContent = message;
        statusElement.classList.remove("d-none");
        errorElement.classList.add("d-none");
    }

    function showError(message) {
        errorElement.textContent = message;
        errorElement.classList.remove("d-none");
        statusElement.classList.add("d-none");
    }

    function clearMessages() {
        statusElement.classList.add("d-none");
        errorElement.classList.add("d-none");
    }

    function setCoordinates(lat, lng, reverse) {
        latitudeInput.value = Number(lat).toFixed(7);
        longitudeInput.value = Number(lng).toFixed(7);
        if (reverse) scheduleReverseGeocode(lat, lng);
    }

    function scheduleReverseGeocode(lat, lng) {
        window.clearTimeout(reverseTimer);
        reverseTimer = window.setTimeout(function () {
            reverseGeocode(lat, lng);
        }, 700);
    }

    async function reverseGeocode(lat, lng) {
        var key = Number(lat).toFixed(5) + "," + Number(lng).toFixed(5);
        if (key === lastReverseKey) return;
        lastReverseKey = key;
        showStatus("Finding the delivery address...");
        try {
            var response = await fetch("/checkout/reverse-geocode?lat="
                + encodeURIComponent(lat) + "&lon=" + encodeURIComponent(lng),
                { headers: { "Accept": "application/json" } });
            var result = await response.json();
            if (!response.ok) throw new Error(result.message || "Address lookup failed.");
            addressInput.value = result.address || "";
            showStatus("Address found. You can edit it before placing your order.");
        } catch (error) {
            showError(error.message || "Address lookup failed. You can enter the address manually.");
        }
    }

    button.addEventListener("click", function () {
        if (!navigator.geolocation) {
            showError("Geolocation is not supported by this browser. You can enter the address manually or move the pin.");
            return;
        }

        button.disabled = true;
        button.innerHTML = '<span class="spinner-border spinner-border-sm me-2" aria-hidden="true"></span>Getting location...';
        clearMessages();

        navigator.geolocation.getCurrentPosition(function (position) {
            button.disabled = false;
            button.innerHTML = '<i class="fa-solid fa-location-crosshairs me-1"></i><span>Use my current location</span>';

            var lat = position.coords.latitude;
            var lng = position.coords.longitude;
            var accuracy = position.coords.accuracy;
            marker.setLatLng([lat, lng]);
            map.setView([lat, lng], accuracy > 100 ? 15 : 17);
            setCoordinates(lat, lng, true);

            if (accuracy > 100) {
                showError("Location accuracy is about " + Math.round(accuracy)
                    + " meters. Please move the pin to the exact delivery point.");
            }
        }, function (error) {
            button.disabled = false;
            button.innerHTML = '<i class="fa-solid fa-location-crosshairs me-1"></i><span>Use my current location</span>';
            if (error.code === 1) {
                showError("Location permission was denied. Enter the address manually or move the pin.");
            } else if (error.code === 3) {
                showError("Location lookup timed out. Try again or enter the address manually.");
            } else {
                showError("Your location could not be found. Enter the address manually or move the pin.");
            }
        }, {
            enableHighAccuracy: true,
            timeout: 10000,
            maximumAge: 0
        });
    });

    marker.on("dragend", function () {
        var point = marker.getLatLng();
        setCoordinates(point.lat, point.lng, true);
    });

    map.on("click", function (event) {
        marker.setLatLng(event.latlng);
        setCoordinates(event.latlng.lat, event.latlng.lng, true);
    });

    async function loadSavedAddresses() {
        try {
            var response = await fetch("/checkout/addresses", { headers: { "Accept": "application/json" } });
            if (!response.ok) return;
            var addresses = await response.json();
            addresses.forEach(function (address) {
                var option = document.createElement("option");
                option.value = address.id;
                option.textContent = address.address;
                option.dataset.address = address.address;
                option.dataset.note = address.note || "";
                option.dataset.latitude = address.latitude || "";
                option.dataset.longitude = address.longitude || "";
                savedAddressSelect.appendChild(option);
            });
        } catch (error) {
            // Manual entry remains available.
        }
    }

    savedAddressSelect.addEventListener("change", function () {
        var option = savedAddressSelect.options[savedAddressSelect.selectedIndex];
        if (!option || !option.value) return;
        addressInput.value = option.dataset.address || "";
        noteInput.value = option.dataset.note || "";
        if (option.dataset.latitude && option.dataset.longitude) {
            var lat = Number(option.dataset.latitude);
            var lng = Number(option.dataset.longitude);
            marker.setLatLng([lat, lng]);
            map.setView([lat, lng], 17);
            setCoordinates(lat, lng, false);
        }
    });

    saveButton.addEventListener("click", async function () {
        if (!addressInput.value.trim() || addressInput.value.trim().length < 5) {
            showError("Enter a delivery address with at least 5 characters before saving.");
            addressInput.focus();
            return;
        }
        saveButton.disabled = true;
        var originalHtml = saveButton.innerHTML;
        saveButton.innerHTML = '<span class="spinner-border spinner-border-sm me-2"></span>Saving...';
        try {
            var response = await fetch("/checkout/addresses", {
                method: "POST",
                headers: {
                    "Accept": "application/json",
                    "Content-Type": "application/json",
                    "X-CSRF-TOKEN": csrfToken()
                },
                body: JSON.stringify({
                    address: addressInput.value.trim(),
                    note: noteInput.value.trim(),
                    latitude: latitudeInput.value ? Number(latitudeInput.value) : null,
                    longitude: longitudeInput.value ? Number(longitudeInput.value) : null
                })
            });
            var result = await response.json();
            if (!response.ok) throw new Error(result.message || "Could not save the address.");

            var option = document.createElement("option");
            option.value = result.id;
            option.textContent = result.address;
            option.dataset.address = result.address;
            option.dataset.note = result.note || "";
            option.dataset.latitude = result.latitude || "";
            option.dataset.longitude = result.longitude || "";
            savedAddressSelect.appendChild(option);
            savedAddressSelect.value = result.id;
            showStatus("Address saved.");
        } catch (error) {
            showError(error.message || "Could not save the address.");
        } finally {
            saveButton.disabled = false;
            saveButton.innerHTML = originalHtml;
        }
    });

    loadSavedAddresses();
})();
