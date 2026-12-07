# Onepipe — corpus pt-BR de escrita e raciocínio (v1)

Conteúdo original, produzido para experimentos de pré-treinamento e ajuste supervisionado do Onepipe. Não contém pesos de modelos, conversas privadas, segredos, nem textos copiados de modelos proprietários.

## Arquivos

- `ptbr-writing-reasoning-train-v1.txt`: texto de treino com comunicação clara, precisão, método de resolução de problemas, matemática, programação, segurança, planejamento e fundamentos de modelos de linguagem.
- `ptbr-writing-reasoning-validation-v1.txt`: documentos distintos para uma avaliação inicial de linguagem e raciocínio. Não concatenar ao treino.
- `../sft/instructions-v2-train.jsonl`: 40 pares originais de instrução e resposta para ajuste supervisionado.
- `../sft/instructions-v2-validation.jsonl`: 12 pares separados para validação do ajuste supervisionado.

## Uso

Os dois arquivos TXT são um **conjunto didático pequeno**, útil para testar o fluxo e estabelecer uma base temática. Eles não são um corpus de pré-treinamento amplo e não bastam para produzir um assistente competente. O tamanho combinado é muito inferior ao necessário para ensinar português geral, conhecimento amplo ou raciocínio robusto.

Use o TXT de treino como `train.txt` e o TXT de validação como `validation.txt` apenas para um teste técnico inicial. Para um treinamento mais sério, amplie os dados com fontes variadas cuja licença e permissão de uso tenham sido verificadas. Registre origem, licença, data de coleta e hash; remova duplicatas e dados pessoais; faça a divisão por documento/fonte antes do treino.

O SFT V2 deve usar os dois JSONL V2, mantendo validação fora do treino. Aumentar o número de passos sem aumentar a diversidade dos exemplos pode apenas reforçar memorização e overfitting.

## O que este material pode ensinar

O texto e os exemplos demonstram padrões de escrita, estrutura de explicação, decomposição de problemas, verificação de contas, distinção entre evidência e hipótese, diagnóstico técnico e comunicação de limitações. Isso pode melhorar comportamentos específicos quando o treinamento é adequado, mas não instala um mecanismo geral de raciocínio nem garante respostas corretas.

## Proveniência e licença

Material original escrito para este repositório, disponibilizado sob licença CC0-1.0 para facilitar reutilização e treinamento. A licença deste material não se estende a futuras fontes externas que venham a ser adicionadas ao corpus.
