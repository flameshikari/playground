document.querySelector('.value').innerText = '$0.00000000'

const get = async (usdAmount = 0.5) => {
    const response = await fetch(
        'https://api.binance.com/api/v3/ticker/price?symbol=BTCUSDT',
    );
    if (!response.ok) throw new Error('Failed to fetch BTC price');
    const data = await response.json();
    const btcPriceUsd = Number(data.price);
    const btcAmount = usdAmount / btcPriceUsd;
    return Number(btcAmount.toFixed(8));
}

get().then(amount => {
  document.querySelector('.value').innerText = '$' + amount
}).catch(console.error);