// Calls the backend demo endpoints and shows the result. All output uses textContent (no HTML injection).
(function () {
    var banner = document.getElementById('error-banner');

    function showError(message) {
        banner.textContent = message;
        banner.hidden = false;
    }

    function clearError() {
        banner.hidden = true;
        banner.textContent = '';
    }

    function setBusy(form, busy) {
        var button = form.querySelector('button');
        button.disabled = busy;
        var spinner = button.querySelector('.spinner');
        if (busy && !spinner) {
            spinner = document.createElement('span');
            spinner.className = 'spinner';
            button.prepend(spinner);
        } else if (!busy && spinner) {
            spinner.remove();
        }
    }

    async function call(form) {
        var output = document.getElementById(form.dataset.target + '-response');
        var code = form.elements.code.value.trim();
        clearError();
        output.textContent = '';
        setBusy(form, true);
        try {
            var response = await fetch(form.dataset.endpoint + '?code=' + encodeURIComponent(code),
                {headers: {'Accept': 'application/json'}});
            if (response.status === 401) {
                window.location.href = '/login'; // session expired
                return;
            }
            var body = await response.json().catch(function () { return {}; });
            if (response.ok) {
                output.textContent = JSON.stringify(body, null, 2);
            } else {
                showError(body.message || 'Service unavailable, please try again');
            }
        } catch (e) {
            showError('Could not reach the server, please try again');
        } finally {
            setBusy(form, false);
        }
    }

    document.querySelectorAll('.call-form').forEach(function (form) {
        form.addEventListener('submit', function (event) {
            event.preventDefault();
            call(form);
        });
    });
}());
