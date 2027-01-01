const seats = document.querySelector('#seats');
const result = document.querySelector('#result');
const action = document.querySelector('#try');
let selected = 'A6';
let booked = false;

function render() {
  for (const seat of seats.children) {
    seat.disabled = booked;
    seat.setAttribute('aria-pressed', String(selected === seat.textContent));
  }
  result.textContent = booked
    ? selected + ' booked. One request returns 201 Created. The other returns 409 Conflict.'
    : selected + ' selected. Simulate two people booking this seat at the same time.';
  action.textContent = booked ? 'Cancel booking' : 'Run simulation';
  action.hidden = false;
}

for (let i = 1; i <= 12; i++) {
  const button = document.createElement('button');
  button.textContent = 'A' + i;
  button.addEventListener('click', () => {
    selected = button.textContent;
    render();
  });
  seats.append(button);
}
action.addEventListener('click', () => {
  booked = !booked;
  render();
});
render();
