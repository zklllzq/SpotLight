const TextToSVG = require('text-to-svg');
const textToSVG = TextToSVG.loadSync('/tmp/Roboto-Black.ttf');

const options = {x: 595, y: 952, fontSize: 120, anchor: 'center baseline', letterSpacing: 0.1};
const path = textToSVG.getD('DEBUG', options);

console.log(path);
