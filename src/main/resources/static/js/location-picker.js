(() => {
    'use strict';

    function readCoordinate(input, limit) {
        const value = input.value.trim() === '' ? Number.NaN : Number(input.value);
        return Number.isFinite(value) && Math.abs(value) <= limit ? value : null;
    }

    function selectedPoint(latitude, longitude) {
        const lat = readCoordinate(latitude, 90);
        const lng = readCoordinate(longitude, 180);
        return lat === null || lng === null ? null : [lat, lng];
    }

    function createMap(element, point) {
        element.hidden = false;
        const map = L.map(element, {zoomControl: false, scrollWheelZoom: false})
            .setView(point || [50.4501, 30.5234], 13);
        L.control.zoom({zoomInTitle: 'Збільшити', zoomOutTitle: 'Зменшити'}).addTo(map);
        map.attributionControl.setPrefix(false);
        return map;
    }

    function updateMarker(map, marker, point, choose) {
        if (marker) {
            marker.setLatLng(point);
            return marker;
        }
        const created = L.marker(point, {draggable: true, title: 'Обране місце', alt: 'Обране місце'}).addTo(map);
        created.on('dragend', () => choose(created.getLatLng()));
        return created;
    }

    function updateCircle(map, circle, point, radiusKm) {
        if (!Number.isFinite(radiusKm) || radiusKm <= 0) {
            circle?.remove();
            return null;
        }
        const current = circle || L.circle(point, {color: '#216b48', fillOpacity: 0.12, interactive: false}).addTo(map);
        return current.setLatLng(point).setRadius(radiusKm * 1000);
    }

    function moveToSelection(map, point, circle) {
        if (circle) {
            map.fitBounds(circle.getBounds(), {padding: [15, 15], maxZoom: 13});
        } else {
            map.panTo(point);
        }
    }

    function feedbackMessage(point, tileFailed, circle, radiusKm) {
        if (tileFailed) {
            return point ? 'Не вдалося завантажити карту. Перевірте координати вручну.'
                : 'Карта недоступна. Введіть координати вручну.';
        }
        if (!point) return 'Місце ще не обрано.';
        return 'Місце обрано на карті' + (circle ? ' · радіус ' + radiusKm + ' км' : '');
    }

    function bindFields(latitude, longitude, radius, manual, clearButton, render) {
        for (const input of [latitude, longitude]) {
            input.addEventListener('change', () => render(true));
            // Native validation must be able to focus an invalid field inside details.
            input.addEventListener('invalid', () => { manual.open = true; });
        }
        radius?.addEventListener('change', () => render(true));
        if (clearButton) {
            clearButton.hidden = false;
            clearButton.addEventListener('click', () => {
                latitude.value = longitude.value = '';
                if (radius) radius.value = '';
                render();
            });
        }
    }

    function initializePicker(picker) {
        const latitude = document.getElementById(picker.dataset.latitude);
        const longitude = document.getElementById(picker.dataset.longitude);
        const radius = document.getElementById(picker.dataset.radius);
        const fields = picker.closest('.location-fields');
        const manual = fields.querySelector('.coordinate-fields');
        if (!window.L) {
            manual.open = true;
            return;
        }

        const map = createMap(picker.querySelector('.location-map'), selectedPoint(latitude, longitude));
        const feedback = picker.querySelector('.map-feedback');
        const centerButton = picker.querySelector('.map-center');
        let tileFailed = false;
        let marker = null;
        let circle = null;

        function render(moveMap = false) {
            const point = selectedPoint(latitude, longitude);
            const radiusKm = radius ? Number(radius.value) : 0;
            if (point) {
                marker = updateMarker(map, marker, point, choose);
                circle = updateCircle(map, circle, point, radiusKm);
                if (moveMap) moveToSelection(map, point, circle);
            } else {
                marker?.remove();
                circle?.remove();
                marker = circle = null;
            }
            feedback.textContent = feedbackMessage(point, tileFailed, circle, radiusKm);
        }

        function choose(point) {
            const wrapped = point.wrap();
            latitude.value = wrapped.lat.toFixed(6);
            longitude.value = wrapped.lng.toFixed(6);
            render();
        }

        manual.open = false;
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
        }).on('tileerror', () => {
            tileFailed = true;
            manual.open = true;
            render();
        }).addTo(map);
        map.on('click', event => choose(event.latlng));
        centerButton.hidden = false;
        centerButton.addEventListener('click', () => choose(map.getCenter()));
        bindFields(latitude, longitude, radius, manual, fields.querySelector('.clear-area'), render);
        render(true);
    }

    document.querySelectorAll('.location-picker').forEach(initializePicker);
})();
