document.addEventListener("submit", event => {
    const form = event.target;
    const action = event.submitter?.dataset.confirm || form.dataset.confirm;
    if (action && !window.confirm(action)) {
        event.preventDefault();
    }
});
